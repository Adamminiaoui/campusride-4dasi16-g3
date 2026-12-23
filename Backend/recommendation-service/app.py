"""Recommendation Service. DEMO_MODE=true : trajets fictifs et aucun controle de jeton, demonstration locale seulement."""
import asyncio
import logging
import os
import socket
from contextlib import asynccontextmanager
from datetime import date, datetime, time, timezone
from http import HTTPStatus
from typing import Annotated

import httpx
import jwt
from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import FileResponse, JSONResponse
from pydantic import AliasChoices, BaseModel, ConfigDict, Field
from py_eureka_client.eureka_client import EurekaClient

import events
from store import Store

LOG_FILE = os.getenv("LOG_FILE")
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s",
                    handlers=[logging.StreamHandler()] + ([logging.FileHandler(LOG_FILE, encoding="utf-8")] if LOG_FILE else []))
log = logging.getLogger("recommendation")

DEMO = os.getenv("DEMO_MODE", "false").lower() == "true"
PORT = int(os.getenv("PORT", "8088"))
EUREKA = os.getenv("EUREKA_SERVER_URL", "http://localhost:8761/eureka/")
ISSUER = os.getenv("KEYCLOAK_ISSUER", "http://localhost:8180/realms/campusride")
JWKS_URL = os.getenv("KEYCLOAK_JWK_SET_URI", ISSUER + "/protocol/openid-connect/certs")
INTERNAL_KEY = os.getenv("INTERNAL_API_KEY", "")
MONGO_URL = os.getenv("MONGO_URL", "mongodb://localhost:27017")
MONGO_DB = os.getenv("MONGO_DB", "recommendation_db")
RABBIT_URL = os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost/")
INSTANCE = f"{socket.gethostname()}:{PORT}"
NEUTRAL = 2.5
KNOWN_DRIVER_BONUS = 5
jwks = jwt.PyJWKClient(JWKS_URL, cache_keys=True, timeout=3)


class Ride(BaseModel):
    """Champs publics historiques a gauche, noms du DTO de Ride acceptes en entree."""
    model_config = ConfigDict(populate_by_name=True)
    id: int
    fromCityId: int = Field(validation_alias=AliasChoices("departureCityId", "fromCityId"))
    toCityId: int = Field(validation_alias=AliasChoices("destinationCityId", "toCityId"))
    departureTime: datetime
    price: float = Field(ge=0, validation_alias=AliasChoices("pricePerSeat", "price"))
    availableSeats: int = Field(ge=0)
    driverId: int
    status: str
    fromCity: str | None = Field(None, validation_alias=AliasChoices("departureCity", "fromCity"))
    toCity: str | None = Field(None, validation_alias=AliasChoices("destinationCity", "toCity"))


class User(BaseModel):
    id: int
    token: str


@asynccontextmanager
async def lifespan(app: FastAPI):
    if not DEMO and not INTERNAL_KEY:
        raise RuntimeError("INTERNAL_API_KEY est obligatoire")
    app.state.http = httpx.AsyncClient(timeout=httpx.Timeout(3.0, connect=2.0), trust_env=False)
    app.state.store = Store(MONGO_URL, MONGO_DB)
    ip = os.getenv("INSTANCE_IP") or ("127.0.0.1" if DEMO else socket.gethostbyname(socket.gethostname()))
    app.state.eureka = EurekaClient(eureka_server=EUREKA, app_name="recommendation-service", instance_port=PORT,
                                    instance_ip=ip, instance_host=ip, instance_id=f"recommendation-service:{INSTANCE}")
    consumer = None if DEMO else asyncio.create_task(events.connect(RABBIT_URL, app.state.store))
    try:
        await app.state.eureka.start()
        yield
    finally:
        await app.state.eureka.stop()
        if consumer:
            consumer.cancel()
            result = (await asyncio.gather(consumer, return_exceptions=True))[0]
            if not isinstance(result, BaseException):
                await result.close()
        await app.state.store.close()
        await app.state.http.aclose()


app = FastAPI(title="CampusRide Recommendation Service", lifespan=lifespan)


@app.middleware("http")
async def instance_header(request: Request, call_next):
    response = await call_next(request)
    response.headers["X-Instance"] = INSTANCE
    return response


def error(status: int, message: str):
    return JSONResponse(status_code=status, content={"status": status, "error": HTTPStatus(status).phrase,
        "message": message, "timestamp": datetime.now(timezone.utc).isoformat()})


@app.exception_handler(HTTPException)
async def http_error(request: Request, exc: HTTPException):
    return error(exc.status_code, str(exc.detail))


@app.exception_handler(RequestValidationError)
async def validation_error(request: Request, exc: RequestValidationError):
    return error(400, "Parametres invalides : " + "; ".join(".".join(map(str, x["loc"])) + ": " + x["msg"] for x in exc.errors()))


@app.get("/demo", include_in_schema=False)
async def demo_page():
    if not DEMO:
        raise HTTPException(404, "Page introuvable")
    return FileResponse(os.path.join(os.path.dirname(__file__), "demo.html"))


@app.get("/health", include_in_schema=False)
async def health(request: Request):
    try:
        await request.app.state.store.ping()
    except Exception:
        return error(503, "MongoDB indisponible")
    return {"status": "UP"}


@app.get("/api/recommendations/hello")
async def hello():
    return f"Recommendation Service OK - {INSTANCE}"


def decode(token: str):
    """Signature (cles publiques de Keycloak), iss, exp et uid obligatoires."""
    key = jwks.get_signing_key_from_jwt(token).key
    return jwt.decode(token, key, algorithms=["RS256"], issuer=ISSUER,
                      options={"require": ["iss", "exp", "uid"], "verify_aud": False})


# Fonction synchrone : FastAPI l'execute dans un thread, le telechargement des cles ne bloque donc pas le service.
def authenticate(authorization: Annotated[str | None, Header()] = None) -> User | None:
    if DEMO:
        return None
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Jeton Bearer requis")
    token = authorization[7:]
    try:
        return User(id=int(decode(token)["uid"]), token=token)
    except jwt.PyJWKClientConnectionError:
        raise HTTPException(503, "Keycloak indisponible")
    except (jwt.PyJWTError, ValueError):
        raise HTTPException(401, "Jeton invalide ou expire")


async def request_service(request: Request, name: str, path: str, params=None, user: User | None = None):
    headers = {"X-Internal-Key": INTERNAL_KEY}
    if user:
        headers["Authorization"] = f"Bearer {user.token}"

    async def call(url):
        response = await request.app.state.http.get(url, params=params, headers=headers)
        response.raise_for_status()
        return response.json()
    return await request.app.state.eureka.walk_nodes(name, path, walker=call)


async def section(unavailable: list, name: str, call, default):
    """Partenaire en panne : valeur par defaut, et nom ajoute a unavailable."""
    try:
        return await call
    except Exception as exc:
        log.warning("%s indisponible : %s", name, type(exc).__name__)
        if name not in unavailable:
            unavailable.append(name)
        return default


def score(ride: Ride, preferred: time, budget: float, reputation: float):
    actual = ride.departureTime.hour * 60 + ride.departureTime.minute
    target = preferred.hour * 60 + preferred.minute
    time_score = max(0.0, 1.0 - abs(actual - target) / 180.0)
    price_score = max(0.0, 1.0 - ride.price / budget) if budget > 0 else 1.0
    rating_score = max(0.0, min(1.0, reputation / 5.0))
    return round(100 * (0.4 * time_score + 0.35 * price_score + 0.25 * rating_score), 2)


async def fresh_ratings(request, drivers, user, unavailable):
    """Notes de Review ; en cas de panne, derniere copie recue par ReputationUpdated."""
    if not drivers:
        return {}
    rows = await section(unavailable, "review", request_service(request, "review-service", "/internal/reviews/reputation",
                         {"ids": ",".join(map(str, drivers))}, user), None)
    if rows is None:
        return await section(unavailable, "mongodb", request.app.state.store.ratings(drivers), {})
    return {r["userId"]: (float(r["averageRating"]), r["reviewCount"]) for r in rows if r["reviewCount"]}


@app.get("/api/recommendations", summary="G1 : trajets conseilles (Ride + Booking + Review)")
async def recommendations(request: Request, response: Response, fromCityId: Annotated[int, Query(gt=0)],
    toCityId: Annotated[int, Query(gt=0)], date: date,
    preferredTime: time, maxPrice: Annotated[float, Query(ge=0, allow_inf_nan=False)],
    minSeats: Annotated[int, Query(gt=0)], user: User | None = Depends(authenticate)):
    if fromCityId == toCityId:
        raise HTTPException(400, "Les villes de depart et d'arrivee doivent etre differentes")
    unavailable, history = [], []
    if DEMO:
        rides = [Ride(id=i, fromCityId=fromCityId, toCityId=toCityId,
            departureTime=datetime.combine(date, time(hour)), price=price, availableSeats=seats,
            driverId=driver, status="PUBLISHED", fromCity="Départ", toCity="Destination")
            for i, hour, price, seats, driver in [(1, 8, 12, 3, 11), (2, 9, 8, 2, 12), (3, 11, 16, 1, 13)]]
        ratings = {11: (4.8, 5), 12: (3.5, 2), 13: (5.0, 1)}
    else:
        try:
            data = await request_service(request, "ride-service", "/api/rides", {"departureCityId": fromCityId,
                "destinationCityId": toCityId, "date": date.isoformat(), "maxPrice": maxPrice, "minSeats": minSeats}, user)
            rides = [Ride.model_validate(item["ride"]) for item in data["content"]]
        except Exception as exc:
            raise HTTPException(503, "Ride Service indisponible ou reponse incompatible") from exc
        history = await section(unavailable, "booking",
            request_service(request, "booking-service", "/internal/bookings", {"userId": user.id}, user), [])

    booked = {b["rideId"] for b in history if b["status"] in ("PENDING", "CONFIRMED")}
    known = {b["driverId"] for b in history if b["status"] == "COMPLETED"}
    candidates = [r for r in rides if r.fromCityId == fromCityId and r.toCityId == toCityId
        and r.departureTime.date() == date and r.status == "PUBLISHED" and r.price <= maxPrice and r.availableSeats >= minSeats
        and r.id not in booked and (user is None or r.driverId != user.id)]
    if not DEMO:
        ratings = await fresh_ratings(request, list(dict.fromkeys(r.driverId for r in candidates)), user, unavailable)

    result = []
    for ride in candidates:
        rating, count = ratings.get(ride.driverId, (NEUTRAL, 0))
        explanation = f"Horaire {ride.departureTime:%H:%M}, prix {ride.price:.2f}, note " + ("neutre" if not count else f"{rating:.1f}/5")
        points = score(ride, preferredTime, maxPrice, rating)
        if ride.driverId in known:
            points = min(100, round(points + KNOWN_DRIVER_BONUS, 2))
            explanation += ", conducteur deja connu"
        result.append({**ride.model_dump(mode="json"), "driverRating": rating, "ratingNeutral": not count,
                       "score": points, "explanation": explanation})
    # La liste garde son format d'origine : les pannes partielles sont signalees dans un en-tete.
    if unavailable:
        response.headers["X-Unavailable-Sections"] = ",".join(unavailable)
    return sorted(result, key=lambda item: (-item["score"], item["id"]))[:10]


@app.get("/api/recommendations/drivers", summary="G2 : conducteurs fiables (User + Vehicle & Driver + Review)")
async def drivers(request: Request, limit: Annotated[int, Query(ge=1, le=10)] = 5, user: User | None = Depends(authenticate)):
    try:
        found = await request.app.state.store.best_drivers(limit * 2)
    except Exception as exc:
        raise HTTPException(503, "MongoDB indisponible") from exc
    ids, unavailable = [d["_id"] for d in found], []
    ratings = await fresh_ratings(request, ids, user, unavailable)

    async def check(driver_id):
        profile, status = await asyncio.gather(
            section(unavailable, "user", request_service(request, "user-service", f"/internal/users/{driver_id}", user=user), None),
            section(unavailable, "vehicle", request_service(request, "vehicle-driver-service",
                                                            f"/internal/drivers/{driver_id}/status", user=user), None))
        if (profile and profile["status"] != "ACTIVE") or (status and status["verificationStatus"] != "VERIFIED"):
            return None
        rating, count = ratings.get(driver_id, (None, 0))
        return {"driverId": driver_id, "firstName": profile and profile["firstName"], "averageRating": rating,
                "reviewCount": count, "verified": bool(status)}

    rows = [r for r in await asyncio.gather(*(check(i) for i in ids)) if r]
    rows.sort(key=lambda r: (-(r["averageRating"] or 0), -r["reviewCount"], r["driverId"]))
    return {"content": rows[:limit], "unavailableSections": unavailable}


@app.get("/api/recommendations/popular-routes", summary="G3 : liaisons les plus reservees (evenements Ride et Booking)")
async def popular_routes(request: Request, limit: Annotated[int, Query(ge=1, le=20)] = 5):
    try:
        return await request.app.state.store.popular_routes(limit)
    except Exception as exc:
        raise HTTPException(503, "MongoDB indisponible") from exc
