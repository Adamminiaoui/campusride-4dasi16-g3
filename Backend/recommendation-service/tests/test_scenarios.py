"""Partenaires, jetons et base simules : aucun reseau."""
import asyncio
import json
import uuid
from datetime import datetime, timedelta, timezone

import jwt
import pytest
from cryptography.hazmat.primitives.asymmetric import rsa
from fastapi.testclient import TestClient

import app as service
import events

KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
PARAMS = {"fromCityId": 1, "toCityId": 2, "date": "2026-12-01", "preferredTime": "08:00", "maxPrice": 20, "minSeats": 1}


def token(key=KEY, minutes=5, issuer=service.ISSUER, **claims):
    return jwt.encode({"iss": issuer, "uid": 1, "exp": datetime.now(timezone.utc) + timedelta(minutes=minutes), **claims},
                      key, algorithm="RS256")


def ride(id, driver, price=10):
    return {"ride": {"id": id, "driverId": driver, "vehicleId": 1, "departureCityId": 1, "departureCity": "Tunis",
                     "destinationCityId": 2, "destinationCity": "Sfax", "departureTime": "2026-12-01T08:00:00",
                     "pricePerSeat": price, "totalSeats": 4, "availableSeats": 3, "status": "PUBLISHED"}, "driverReputation": None}


class FakeStore:
    def __init__(self): self.calls = []
    async def ratings(self, ids): return {11: (4.0, 3)}
    async def best_drivers(self, limit): return [{"_id": 11}, {"_id": 12}, {"_id": 13}]
    def __getattr__(self, name):
        async def record(event): self.calls.append((name, event))
        return record


@pytest.fixture
def client(monkeypatch):
    monkeypatch.setattr(service, "DEMO", False)
    monkeypatch.setattr(service.jwks, "get_signing_key_from_jwt", lambda _: type("K", (), {"key": KEY.public_key()}))
    remote = {}

    async def fake(request, name, path, params=None, user=None):
        value = remote.get(name + path)
        if value is None:
            raise ConnectionError(name)
        return value
    monkeypatch.setattr(service, "request_service", fake)
    service.app.state.store = FakeStore()
    client = TestClient(service.app)
    client.remote = remote
    return client


def get(client, path="", params=None, **claims):
    return client.get("/api/recommendations" + path, params=params, headers={"Authorization": "Bearer " + token(**claims)})


def test_tokens(client):
    client.remote["ride-service/api/rides"] = {"content": []}
    assert client.get("/api/recommendations", params=PARAMS).status_code == 401
    assert get(client, params=PARAMS).status_code == 200
    assert get(client, params=PARAMS, minutes=-1).status_code == 401
    assert get(client, params=PARAMS, issuer="http://autre").status_code == 401
    assert get(client, params=PARAMS, uid=None).status_code == 401
    other = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    assert get(client, params=PARAMS, key=other).status_code == 401


def test_personalised_recommendations(client):
    client.remote["ride-service/api/rides"] = {"content": [ride(1, 11), ride(2, 12), ride(3, 13), ride(4, 1)]}
    client.remote["booking-service/internal/bookings"] = [
        {"rideId": 3, "driverId": 13, "status": "CONFIRMED"}, {"rideId": 90, "driverId": 12, "status": "COMPLETED"}]
    client.remote["review-service/internal/reviews/reputation"] = [
        {"userId": 11, "averageRating": 4.0, "reviewCount": 2}, {"userId": 12, "averageRating": 4.0, "reviewCount": 2}]
    response = get(client, params=PARAMS)
    # 3 = deja reserve, 4 = mon propre trajet ; 12 = conducteur deja connu, donc premier
    assert [r["id"] for r in response.json()] == [2, 1]
    assert response.json()[0]["fromCity"] == "Tunis" and response.json()[0]["price"] == 10
    assert "X-Unavailable-Sections" not in response.headers


def test_partial_answer_uses_the_event_copy(client):
    client.remote["ride-service/api/rides"] = {"content": [ride(1, 11)]}
    response = get(client, params=PARAMS)
    assert response.json()[0]["driverRating"] == 4.0
    assert response.headers["X-Unavailable-Sections"] == "booking,review"
    client.remote.clear()
    assert get(client, params=PARAMS).status_code == 503


def test_reliable_drivers(client):
    client.remote.update({
        "review-service/internal/reviews/reputation": [{"userId": 11, "averageRating": 4.5, "reviewCount": 2}],
        "user-service/internal/users/11": {"status": "ACTIVE", "firstName": "Sarra"},
        "user-service/internal/users/12": {"status": "DISABLED", "firstName": "X"},
        "user-service/internal/users/13": {"status": "ACTIVE", "firstName": "Y"},
        **{f"vehicle-driver-service/internal/drivers/{i}/status": {"verificationStatus": s}
           for i, s in ((11, "VERIFIED"), (12, "VERIFIED"), (13, "PENDING"))}})
    data = get(client, "/drivers").json()
    assert [d["driverId"] for d in data["content"]] == [11]
    assert data["unavailableSections"] == []


def test_events():
    store = FakeStore()
    def body(type, **fields): return json.dumps({"type": type, "version": 1, "eventId": str(uuid.uuid4()), **fields}).encode()
    asyncio.run(events.apply(store, "ride.published.v1", body("RidePublished", rideId=1)))
    assert store.calls[0][0] == "ride"
    for key, bad in (("ride.published.v1", body("RideCancelled")), ("ride.published.v1", b"{"), ("user.registered.v1", b"{}")):
        with pytest.raises(ValueError):
            asyncio.run(events.apply(store, key, bad))
