"""Petit client HTTP de la Gateway, partage par les donnees de demonstration et les tests. Bibliotheque standard seule."""
import json
import os
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timedelta

GATEWAY = os.getenv("GATEWAY_URL", "http://localhost:8089")
PASSWORD = os.getenv("DEMO_PASSWORD", "Campus-2026")
GOOD_CARD, BAD_CARD = "4242424242424242", "4000000000000002"
PDF = b"%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n"


class Answer:
    def __init__(self, status, headers, raw):
        self.status, self.headers, self.raw = status, headers, raw
        try:
            self.json = json.loads(raw) if raw else None
        except ValueError:
            self.json = None

    def __repr__(self):
        return f"{self.status} {self.raw[:300].decode('utf-8', 'replace')}"


def call(method, path, body=None, token=None, headers=None, raw=None):
    headers = dict(headers or {})
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        raw, headers["Content-Type"] = json.dumps(body).encode(), "application/json"
    request = urllib.request.Request(GATEWAY + path, data=raw, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=30) as r:
            return Answer(r.status, r.headers, r.read())
    except urllib.error.HTTPError as e:
        return Answer(e.code, e.headers, e.read())


def ok(answer, *statuses):
    if answer.status not in (statuses or (200, 201, 204)):
        raise AssertionError(f"reponse inattendue : {answer!r}")
    return answer.json


def wait_for(check, seconds=40, what="condition"):
    """Attend l'effet d'un evenement RabbitMQ."""
    end, last = time.time() + seconds, None
    while time.time() < end:
        try:
            last = check()
            if last:
                return last
        except AssertionError as e:
            last = e
        time.sleep(1)
    raise AssertionError(f"{what} : rien apres {seconds} s (dernier etat : {last!r})")


def ready():
    """Un service demarre met quelques secondes a apparaitre dans Eureka puis dans la Gateway."""
    paths = ["/api/rides", "/api/universities"] + [f"/api/{s}/hello" for s in ("users", "vehicles", "rides", "bookings", "payments", "reviews", "recommendations")]
    wait_for(lambda: all(call("GET", p).status == 200 for p in paths), 180, "services prets")


def login(email, password=None):
    return ok(call("POST", "/api/auth/login", {"email": email, "password": password or PASSWORD}))["token"]


def upload(token, vehicle, kind, content=PDF):
    b = uuid.uuid4().hex
    raw = (f'--{b}\r\nContent-Disposition: form-data; name="type"\r\n\r\n{kind}\r\n--{b}\r\nContent-Disposition: form-data; '
           f'name="file"; filename="{kind}.pdf"\r\nContent-Type: application/pdf\r\n\r\n').encode() + content + f"\r\n--{b}--\r\n".encode()
    return call("POST", f"/api/vehicles/{vehicle}/documents", token=token, raw=raw,
                headers={"Content-Type": f"multipart/form-data; boundary={b}"})


def verified_vehicle(token, admin, plate, brand="Kia", model="Rio", color="Blanche", seats=4):
    v = ok(call("POST", "/api/vehicles", {"brand": brand, "model": model, "plate": plate, "seats": seats, "color": color}, token))
    for kind in ("DRIVER_LICENSE", "VEHICLE_REGISTRATION", "INSURANCE"):
        ok(upload(token, v["id"], kind))
    request = next(r for r in ok(call("GET", "/api/admin/verifications?status=PENDING", token=admin)) if r["vehicleId"] == v["id"])
    ok(call("PUT", f"/api/admin/verifications/{request['id']}", {"status": "VERIFIED", "adminComment": "Documents conformes"}, admin))
    return v["id"]


def cities():
    return {c["name"]: c["id"] for c in ok(call("GET", "/api/cities"))}


def publish(token, vehicle, start, end, when, price=12, seats=3, place="Gare principale"):
    return call("POST", "/api/rides", {"vehicleId": vehicle, "departureCityId": start, "destinationCityId": end, "meetingPoint": place,
                "departureTime": when.strftime("%Y-%m-%dT%H:%M:%S"), "pricePerSeat": price, "totalSeats": seats}, token)


def book(token, ride, seats=1, card=GOOD_CARD):
    return call("POST", "/api/bookings", {"rideId": ride, "seats": seats, "cardNumber": card}, token)


def at(days, hour, minute=0):
    return (datetime.now() + timedelta(days=days)).replace(hour=hour, minute=minute, second=0, microsecond=0)
