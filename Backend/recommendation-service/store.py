"""Copies locales alimentees par RabbitMQ (MongoDB). Chaque ecriture est un upsert : rejouer un evenement ne change rien."""
from pymongo import AsyncMongoClient
from pymongo.errors import DuplicateKeyError


class Store:
    def __init__(self, url: str, name: str):
        self.client = AsyncMongoClient(url, serverSelectionTimeoutMS=3000)
        self.db = self.client[name]

    async def close(self):
        await self.client.close()

    async def ping(self):
        await self.client.admin.command("ping")

    async def _newer(self, user_id: int, version_field: str, version: int, values: dict):
        """N'applique que la version la plus recente : un evenement en retard est ignore."""
        try:
            await self.db.users.update_one(
                {"_id": user_id, "$or": [{version_field: {"$lt": version}}, {version_field: {"$exists": False}}]},
                {"$set": {**values, version_field: version}}, upsert=True)
        except DuplicateKeyError:
            pass  # le document existe avec une version egale ou plus recente

    # --- utilisateurs et conducteurs
    async def registered(self, event):
        await self.db.users.update_one({"_id": event["userId"]}, {"$set": {"universityId": event.get("universityId")},
                                       "$setOnInsert": {"status": "ACTIVE"}}, upsert=True)

    async def account(self, event):
        await self._newer(event["userId"], "accountVersion", event["accountVersion"], {"status": event["status"]})

    async def reputation(self, event):
        await self._newer(event["userId"], "reputationVersion", event["reputationVersion"],
                          {"rating": float(event["newAverage"]), "reviewCount": event["reviewCount"]})

    async def vehicle(self, event):
        action = "$addToSet" if event["type"] == "VehicleVerified" else "$pull"
        await self.db.users.update_one({"_id": event["driverId"]}, {action: {"vehicles": event["vehicleId"]}}, upsert=True)

    # --- trajets et reservations
    async def ride(self, event):
        route = {k: event[k] for k in ("driverId", "departureCityId", "destinationCityId", "departureTime")}
        if event["type"] == "RidePublished":  # n'efface jamais une annulation deja recue
            update = {"$set": route, "$setOnInsert": {"status": "PUBLISHED"}}
        else:
            update = {"$set": {**route, "status": event["status"]}}
        await self.db.rides.update_one({"_id": event["rideId"]}, update, upsert=True)

    async def booking(self, event):
        rank = {"CONFIRMED": 1, "COMPLETED": 2, "CANCELLED": 2}[event["status"]]
        try:
            await self.db.bookings.update_one(
                {"_id": event["bookingId"], "$or": [{"rank": {"$lt": rank}}, {"rank": {"$exists": False}}]},
                {"$set": {k: event[k] for k in ("rideId", "driverId", "passengerId", "seats", "status")} | {"rank": rank}},
                upsert=True)
        except DuplicateKeyError:
            pass

    # --- lectures
    async def ratings(self, ids):
        rows = self.db.users.find({"_id": {"$in": list(ids)}, "reviewCount": {"$gt": 0}})
        return {row["_id"]: (row["rating"], row["reviewCount"]) async for row in rows}

    async def disabled(self, ids):
        return {row["_id"] async for row in self.db.users.find({"_id": {"$in": list(ids)}, "status": "DISABLED"}, {"_id": 1})}

    async def best_drivers(self, limit):
        rows = self.db.users.find({"vehicles.0": {"$exists": True}, "status": {"$ne": "DISABLED"}})
        return [row async for row in rows.sort([("rating", -1), ("reviewCount", -1), ("_id", 1)]).limit(limit)]

    async def popular_routes(self, limit):
        cursor = await self.db.bookings.aggregate([
            {"$match": {"status": {"$ne": "CANCELLED"}}},
            {"$lookup": {"from": "rides", "localField": "rideId", "foreignField": "_id", "as": "ride"}},
            {"$unwind": "$ride"},
            {"$group": {"_id": {"from": "$ride.departureCityId", "to": "$ride.destinationCityId"},
                        "bookings": {"$sum": 1}, "seats": {"$sum": "$seats"}, "rides": {"$addToSet": "$rideId"}}},
            {"$sort": {"seats": -1, "_id.from": 1, "_id.to": 1}}, {"$limit": limit}])
        return [{"departureCityId": r["_id"]["from"], "destinationCityId": r["_id"]["to"], "bookings": r["bookings"],
                 "seats": r["seats"], "rides": len(r["rides"])} async for r in cursor]
