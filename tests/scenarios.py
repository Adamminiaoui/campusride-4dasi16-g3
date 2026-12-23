"""Verifie les scenarios CampusRide sur la plateforme Docker, uniquement par la Gateway (port 8089).
Usage : python tests/scenarios.py            (environ 2 minutes, avec de nouveaux comptes a chaque fois)
        python tests/scenarios.py --pannes   (arrete puis relance des conteneurs : disjoncteur, copies, evenements en attente)
"""
import base64
import json
import os
import pathlib
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta

ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "Backend/infra/demo"))
env = ROOT / "Backend/.env"
if env.exists():
    for line in env.read_text(encoding="utf-8").splitlines():
        if line.startswith("DEMO_PASSWORD="):
            os.environ.setdefault("DEMO_PASSWORD", line.split("=", 1)[1])
from client import BAD_CARD, at, book, call, cities, login, ok, publish, ready, upload, verified_vehicle, wait_for  # noqa: E402

RUN = datetime.now().strftime("%d%H%M%S")
results = []


def check(name, action):
    try:
        value = action()
        if value is False:
            raise AssertionError("condition fausse")
        results.append((True, name))
        print("OK    ", name, flush=True)
        return value
    except Exception as e:
        results.append((False, name))
        print("ECHEC ", name, "->", type(e).__name__, str(e)[:400], flush=True)


def status(expected, answer):
    assert answer.status == expected, f"attendu {expected}, recu {answer!r}"
    return True


def compose(*args):
    return subprocess.run(["docker", "compose", *args], cwd=ROOT / "Backend", capture_output=True, text=True, check=True).stdout


def person(name):
    email = f"{name.lower()}.{RUN}@test.tn"
    user = ok(call("POST", "/api/auth/register", {"firstName": name, "lastName": "Test", "email": email, "password": "Essai-" + RUN, "universityId": 1}), 201)
    return {"id": user["id"], "email": email, "token": login(email, "Essai-" + RUN)}


def finish():
    failed = [n for good, n in results if not good]
    print(f"\n{len(results) - len(failed)} reussis, {len(failed)} en echec")
    raise SystemExit(1 if failed else 0)


def journey():
    admin, amine = login("admin@campusride.tn"), login("amine@test.tn")
    c = cities()
    print("\n== Securite")
    check("sans jeton : 401", lambda: status(401, call("GET", "/api/bookings/mine")))
    check("jeton modifie : 401", lambda: status(401, call("GET", "/api/bookings/mine", token=amine[:-6] + "AAAAAA")))
    check("passager sur l'administration : 403", lambda: status(403, call("GET", "/api/admin/users", token=amine)))
    check("passager sur les revenus conducteur : 403", lambda: status(403, call("GET", "/api/payments/driver/earnings", token=amine)))
    check("/internal par la Gateway : 404", lambda: status(404, call("GET", "/internal/users/1", token=admin)))
    check("mot de passe faux : 401", lambda: status(401, call("POST", "/api/auth/login", {"email": "amine@test.tn", "password": "x"})))
    claims = json.loads(base64.urlsafe_b64decode(amine.split(".")[1] + "=="))
    check("claims iss, uid et roles", lambda: claims["iss"].endswith("/realms/campusride") and claims["uid"] == 1 and "PASSENGER" in claims["realm_access"]["roles"])

    def direct(service, url, *extra):
        return compose("exec", "-T", "gateway-service", "curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", *extra, f"http://{service}{url}")
    for service, url in (("user-service:8081", "/internal/users/1"), ("vehicle-driver-service:8082", "/internal/drivers/2/status"),
                         ("ride-service:8083", "/internal/rides/1"), ("booking-service-1:8094", "/internal/bookings/1"),
                         ("payment-service:8085", "/internal/payments/booking/1"), ("review-service-1:8086", "/internal/reviews/reputation/2")):
        check(f"{service} /internal sans cle : 401", lambda s=service, u=url: direct(s, u) == "401" or f"recu {direct(s, u)}" == "")

    print("\n== User et Vehicle & Driver")
    with ThreadPoolExecutor(5) as pool:
        d1, d2, d3, p, q = pool.map(person, ("Dalel", "Driss", "Donia", "Pedro", "Qamar"))
    check("inscription et connexion (Keycloak)", lambda: p["token"] and True)
    check("email deja utilise : 409", lambda: status(409, call("POST", "/api/auth/register", {"firstName": "A", "lastName": "B", "email": p["email"], "password": "Essai-1234", "universityId": 1})))
    check("un passager ne publie pas : 403", lambda: status(403, publish(p["token"], 1, c["Tunis"], c["Sfax"], at(1, 8))))
    for i, d in enumerate((d1, d2, d3)):
        d["car"] = check(f"vehicule {i + 1} : ajout, documents, verification", lambda d=d, i=i: verified_vehicle(d["token"], admin, f"{RUN} T {i}"))
    check("faux PDF refuse : 400", lambda: status(400, upload(d1["token"], d1["car"], "INSURANCE", b"MZ faux")))
    check("vehicule d'un autre : 403", lambda: status(403, call("GET", f"/api/vehicles/{d1['car']}", token=d2["token"])))
    check("verification -> role DRIVER chez User et Keycloak", lambda: [d.update(token=login(d["email"], "Essai-" + RUN)) for d in (d1, d2, d3)] and "DRIVER" in ok(call("GET", "/api/users/me", token=d1["token"]))["roles"])
    file = check("dossier conducteur admin (Vehicle + User + Review)", lambda: ok(call("GET", f"/api/admin/verifications/{next(v['id'] for v in ok(call('GET', '/api/admin/verifications?status=VERIFIED', token=admin)) if v['vehicleId'] == d1['car'])}/file", token=admin)))
    check("dossier complet, sans section manquante", lambda: file["unavailableSections"] == [] and len(file["documents"]) == 3 and file["driver"]["fullName"].startswith("Dalel"))
    check("fiche conducteur admin (User + Vehicle)", lambda: ok(call("GET", f"/api/admin/users/{d1['id']}/driver-file", token=admin))["verificationStatus"] == "VERIFIED")

    print("\n== Ride et Booking")
    leave = datetime.now() + timedelta(seconds=45)
    soon = [check(f"trajet proche {i + 1} publie (Ride -> Vehicle)", lambda d=d: ok(publish(d["token"], d["car"], c["Tunis"], c["Zaghouan"], leave), 201)) for i, d in enumerate((d1, d2, d3))]
    late = check("trajet de demain publie", lambda: ok(publish(d1["token"], d1["car"], c["Gafsa"], c["Tozeur"], at(1, 9), 11, 4), 201))
    late2 = check("deuxieme trajet de demain publie", lambda: ok(publish(d2["token"], d2["car"], c["Gafsa"], c["Tozeur"], at(1, 9), 13, 4), 201))
    check("chevauchement refuse : 409", lambda: status(409, publish(d1["token"], d1["car"], c["Gafsa"], c["Tozeur"], at(1, 10))))
    check("vehicule d'un autre conducteur refuse", lambda: publish(d2["token"], d1["car"], c["Gafsa"], c["Tozeur"], at(3, 10)).status in (403, 409, 422))
    check("modification du trajet (Ride + Vehicle + Booking)", lambda: ok(call("PUT", f"/api/rides/{late['id']}", {"vehicleId": d1["car"], "departureCityId": c["Gafsa"], "destinationCityId": c["Tozeur"], "meetingPoint": "Place du marche", "departureTime": at(1, 9).strftime("%Y-%m-%dT%H:%M:%S"), "pricePerSeat": 12, "totalSeats": 4}, d1["token"]))["meetingPoint"] == "Place du marche")
    found = check("recherche avec note (Ride + Review)", lambda: ok(call("GET", f"/api/rides?departureCityId={c['Gafsa']}&destinationCityId={c['Tozeur']}&sort=price")))
    check("recherche complete", lambda: found["unavailableSections"] == [] and late["id"] in [x["ride"]["id"] for x in found["content"]])
    full = check("fiche complete (Ride + User + Vehicle + Review)", lambda: ok(call("GET", f"/api/rides/{late['id']}/full")))
    check("fiche sans section manquante", lambda: full["unavailableSections"] == [] and full["driver"]["firstName"] == "Dalel" and full["vehicle"]["brand"] == "Kia")

    b_late = check("reservation payee (Booking + Ride + Payment)", lambda: ok(book(p["token"], late["id"], 2), 201)["booking"])
    check("places retirees du trajet", lambda: ok(call("GET", f"/api/rides/{late['id']}"))["availableSeats"] == 2)
    check("carte refusee : 402 et places rendues", lambda: status(402, book(q["token"], late["id"], 1, BAD_CARD)) and ok(call("GET", f"/api/rides/{late['id']}"))["availableSeats"] == 2)
    check("trop de places : 409", lambda: status(409, book(q["token"], late["id"], 3)))
    check("conducteur sur son propre trajet refuse", lambda: book(d1["token"], late["id"]).status in (400, 403, 409))
    q_late = check("deuxieme passager", lambda: ok(book(q["token"], late["id"]), 201)["booking"])
    check("reservation d'un autre : 403", lambda: status(403, call("DELETE", f"/api/bookings/{q_late['id']}", token=p["token"])))
    check("evenement PaymentCompleted -> paymentStatus de Booking", lambda: wait_for(lambda: next(b for b in ok(call("GET", "/api/bookings/mine", token=p["token"])) if b["id"] == b_late["id"])["paymentStatus"], what="paymentStatus") and True)
    people = check("passagers du trajet (Booking + Ride + User)", lambda: ok(call("GET", f"/api/bookings/ride/{late['id']}", token=d1["token"])))
    check("passagers avec leur nom", lambda: people["unavailableSections"] == [] and {x["contact"]["fullName"] for x in people["passengers"] if x["booking"]["status"] != "CANCELLED"} == {"Pedro Test", "Qamar Test"})
    check("contact masque pour une reservation annulee", lambda: all(x["contact"] is None for x in people["passengers"] if x["booking"]["status"] == "CANCELLED"))
    check("annulation : places rendues et remboursement", lambda: (lambda r: r["seatsReleased"] and r["refund"] == "REFUNDED")(ok(call("DELETE", f"/api/bookings/{q_late['id']}", token=q["token"]))))
    check("places de nouveau libres, une seule fois", lambda: time.sleep(4) or ok(call("GET", f"/api/rides/{late['id']}"))["availableSeats"] == 2)

    for r in soon:
        ok(book(p["token"], r["id"]), 201)
    q_soon = ok(book(q["token"], soon[0]["id"]), 201)["booking"]
    b_late2 = ok(book(p["token"], late2["id"]), 201)["booking"]
    q_late2 = ok(book(q["token"], late2["id"]), 201)["booking"]
    check("trop tard pour annuler (RideDepartingSoon) : 409", lambda: status(409, call("DELETE", f"/api/bookings/{q_soon['id']}", token=q["token"])))
    check("cloture avant le depart refusee : 409", lambda: status(409, call("POST", f"/api/bookings/ride/{late['id']}/complete-ride", token=d1["token"])))

    check("vehicule utilise par un trajet : suppression refusee 409 (Vehicle -> Ride)", lambda: status(409, call("DELETE", f"/api/vehicles/{d1['car']}", token=d1["token"])))
    over = check("vue d'ensemble du conducteur (Vehicle + Ride + Review)", lambda: ok(call("GET", "/api/vehicles/me/overview", token=d1["token"])))
    check("vue d'ensemble sans section manquante", lambda: over["unavailableSections"] == [])
    check("fermer son compte avec une reservation : 409 (User + Booking + Ride)", lambda: status(409, call("DELETE", "/api/users/me", token=q["token"])))
    leaver = person("Rania")
    check("fermer son compte sans rien en cours", lambda: call("DELETE", "/api/users/me", token=leaver["token"]).status in (200, 204) and status(403, call("POST", "/api/auth/login", {"email": leaver["email"], "password": "Essai-" + RUN})))

    print("\n== Annulation d'un trajet (evenements)")
    check("trajet annule par le conducteur", lambda: ok(call("PUT", f"/api/rides/{late2['id']}/cancel", token=d2["token"]))["status"] == "CANCELLED")
    def booking_of(user, booking):
        return next(b for b in ok(call("GET", "/api/bookings/mine", token=user["token"])) if b["id"] == booking["id"])
    check("RideCancelled -> reservations annulees", lambda: wait_for(lambda: booking_of(p, b_late2)["status"] == "CANCELLED" and booking_of(q, q_late2)["status"] == "CANCELLED", what="annulation"))
    check("BookingCancelled -> remboursement chez Payment", lambda: wait_for(lambda: next(x for x in ok(call("GET", "/api/payments/mine", token=q["token"])) if x["bookingId"] == q_late2["id"])["status"] == "REFUNDED", what="remboursement"))
    check("PaymentRefunded -> paymentStatus de Booking", lambda: wait_for(lambda: booking_of(q, q_late2)["paymentStatus"] == "REFUNDED", what="REFUNDED"))

    print("\n== Fin de trajet, avis, reputation")
    time.sleep(max(0, (leave - datetime.now()).total_seconds() + 1))
    for i, (d, r) in enumerate(zip((d1, d2, d3), soon)):
        check(f"trajet {i + 1} termine (Booking -> Ride)", lambda d=d, r=r: ok(call("POST", f"/api/bookings/ride/{r['id']}/complete-ride", token=d["token"]))["status"] == "COMPLETED")
    check("RideCompleted -> compteur du vehicule", lambda: wait_for(lambda: ok(call("GET", f"/api/vehicles/{d1['car']}", token=d1["token"]))["completedRides"] == 1, what="compteur"))
    check("BookingCompleted -> revenus (Payment + Ride + Booking)", lambda: wait_for(lambda: (lambda e: e["total"] == 24 and e["unavailableSections"] == [])(ok(call("GET", "/api/payments/driver/earnings", token=d1["token"]))), what="revenus"))
    check("BookingCompleted -> invitation a noter (Review -> User)", lambda: wait_for(lambda: len(ok(call("GET", "/api/users/me/dashboard", token=q["token"]))["reviewsToWrite"]) == 1, what="invitation"))
    check("tableau de bord complet (User + Booking + Payment + Review)", lambda: ok(call("GET", "/api/users/me/dashboard", token=q["token"]))["unavailableSections"] == [])
    check("avis sans avoir voyage refuse", lambda: call("POST", "/api/reviews", {"rideId": soon[1]["id"], "targetUserId": d2["id"], "rating": 1}, q["token"]).status in (403, 409, 422))
    check("avis de Qamar (Review -> Booking)", lambda: ok(call("POST", "/api/reviews", {"rideId": soon[0]["id"], "targetUserId": d1["id"], "rating": 5, "comment": "Parfait"}, q["token"]), 201) and True)
    check("avis donne : l'invitation disparait du tableau de bord", lambda: ok(call("GET", "/api/users/me/dashboard", token=q["token"]))["reviewsToWrite"] == [])
    bad = [check(f"avis {i + 1} de Pedro", lambda d=d, r=r: ok(call("POST", "/api/reviews", {"rideId": r["id"], "targetUserId": d["id"], "rating": 1, "comment": "Texte deplace"}, p["token"]), 201)) for i, (d, r) in enumerate(zip((d1, d2, d3), soon))]
    check("ReputationUpdated -> profil de confiance chez User", lambda: wait_for(lambda: ok(call("GET", f"/api/users/{d1['id']}/trust-profile", token=q["token"]))["reviewCount"] == 2, what="reputation"))
    check("synthese des avis d'un trajet (Review + Ride + Booking)", lambda: ok(call("GET", f"/api/admin/reviews/rides/{soon[0]['id']}/summary", token=admin))["statistics"]["received"] == 2)
    check("fiabilite conducteur (Review + User + Vehicle + Booking)", lambda: (lambda x: x["score"] is not None and x["reason"] == "SCORED")(ok(call("GET", f"/api/admin/drivers/{d1['id']}/reliability", token=admin))))

    print("\n== Moderation et desactivation (evenements en chaine)")
    reports = [ok(call("POST", f"/api/reviews/{r['id']}/report", {"reason": "Propos deplaces"}, d["token"]), 201)["id"] for r, d in zip(bad, (d1, d2, d3))]
    detail = check("detail du signalement (Review + User)", lambda: ok(call("GET", f"/api/admin/reports/{reports[0]}", token=admin)))
    check("auteur identifie", lambda: detail["author"]["firstName"] == "Pedro")
    for i, r in enumerate(reports):
        check(f"signalement {i + 1} accepte", lambda r=r: ok(call("PUT", f"/api/admin/reports/{r}", {"status": "ACCEPTED"}, admin))["status"] == "ACCEPTED")
    check("avis masque : reputation recalculee", lambda: wait_for(lambda: (lambda t: t["reviewCount"] == 1 and float(t["averageRating"]) == 5)(ok(call("GET", f"/api/users/{d1['id']}/trust-profile", token=q["token"]))), what="recalcul"))
    check("3 avertissements -> compte desactive (Review -> User)", lambda: wait_for(lambda: next(u for u in ok(call("GET", "/api/admin/users", token=admin)) if u["id"] == p["id"])["status"] == "DISABLED", 60, "desactivation"))
    check("connexion refusee : 403", lambda: status(403, call("POST", "/api/auth/login", {"email": p["email"], "password": "Essai-" + RUN})))
    check("UserDisabled -> reservation future annulee", lambda: wait_for(lambda: booking_of(p, b_late)["status"] == "CANCELLED", what="annulation"))
    check("places rendues par Ride", lambda: wait_for(lambda: ok(call("GET", f"/api/rides/{late['id']}"))["availableSeats"] == 4, what="places"))
    invited = lambda: ok(call("GET", "/api/users/me/dashboard", token=login(d1["email"], "Essai-" + RUN)))["reviewsToWrite"]
    check("conducteur : une invitation a noter en attente", lambda: len(invited()) >= 1)
    check("conducteur desactive -> trajet annule et vehicule suspendu", lambda: status(200, call("PUT", f"/api/admin/users/{d1['id']}/status", {"status": "DISABLED"}, admin)) and wait_for(lambda: ok(call("GET", f"/api/rides/{late['id']}"))["status"] == "CANCELLED" and ok(call("GET", f"/api/vehicles/{d1['car']}", token=admin))["suspended"], what="suspension"))
    check("UserReactivated -> vehicule de nouveau actif", lambda: status(200, call("PUT", f"/api/admin/users/{d1['id']}/status", {"status": "ACTIVE"}, admin)) and wait_for(lambda: not ok(call("GET", f"/api/vehicles/{d1['car']}", token=admin))["suspended"], what="reactivation"))

    check("UserDisabled -> invitations annulees par Review", lambda: wait_for(lambda: invited() == [], what="invitations"))

    print("\n== Payment, administration")
    pay = next(x for x in ok(call("GET", "/api/payments/mine", token=q["token"])) if x["bookingId"] == q_soon["id"])
    check("remboursement par l'admin (Payment + Booking)", lambda: ok(call("POST", f"/api/admin/payments/{pay['id']}/refund", {"reason": "Geste commercial"}, admin))["amount"] == 12)
    today = datetime.now().strftime("%Y-%m-%d")
    check("bilan (Payment + User + Ride + Booking)", lambda: (lambda r: r["unavailableSections"] == [] and r["payments"] > 0 and r["topRides"][0]["route"])(ok(call("GET", f"/api/admin/payments/report?from={today}&to={today}", token=admin))) and True)
    check("profil de paiement (User + Payment)", lambda: ok(call("GET", f"/api/admin/users/{q['id']}/payment-profile", token=admin))["refundCount"] >= 2)

    print("\n== Recommendation (FastAPI, MongoDB)")
    third = ok(publish(d3["token"], d3["car"], c["Gafsa"], c["Tozeur"], at(2, 9), 11, 4), 201)
    ask = f"/api/recommendations?fromCityId={c['Gafsa']}&toCityId={c['Tozeur']}&date={at(2, 9):%Y-%m-%d}&preferredTime=09:00&maxPrice=30&minSeats=1"
    advice = check("trajets conseilles (Ride + Booking + Review)", lambda: call("GET", ask, token=q["token"]))
    check("conseil classe et complet", lambda: third["id"] in [x["id"] for x in advice.json] and "X-Unavailable-Sections" not in advice.headers)
    check("VehicleVerified + ReputationUpdated -> conducteurs fiables (User + Vehicle + Review)", lambda: wait_for(lambda: (lambda r: r["content"] and r["unavailableSections"] == [])(ok(call("GET", "/api/recommendations/drivers?limit=10", token=q["token"]))), what="conducteurs"))
    check("RidePublished + BookingConfirmed -> liaisons populaires", lambda: wait_for(lambda: any(r["departureCityId"] == c["Tunis"] and r["destinationCityId"] == c["Zaghouan"] for r in ok(call("GET", "/api/recommendations/popular-routes?limit=20"))), what="liaisons"))

    print("\n== Load balancing et Swagger")
    for path, copies in (("bookings", 2), ("reviews", 2)):
        seen = [call("GET", f"/api/{path}/hello").raw.decode() for _ in range(12)]
        check(f"{path} : {len(set(seen))} instances repondent", lambda s=seen, n=copies: len(set(s)) == n)
        print("       ordre :", " ".join(x.rsplit(":", 1)[1] for x in seen))
    for service, doc in [(s, "v3/api-docs") for s in ("user-service", "vehicle-driver-service", "ride-service", "booking-service", "payment-service", "review-service")] + [("recommendation-service", "openapi.json")]:
        check(f"Swagger {service}", lambda s=service, d=doc: "paths" in ok(call("GET", f"/{s}/{d}")))
    check("page Swagger UI servie par la Gateway", lambda: b"swagger-ui" in call("GET", "/swagger-ui.html").raw)
    check("site servi par la Gateway", lambda: b"CampusRide" in call("GET", "/").raw)
    queues = compose("exec", "-T", "rabbitmq", "rabbitmqctl", "-q", "list_queues", "name", "messages", "--no-table-headers")
    errors = [l for l in queues.splitlines() if ".dlq" in l and not l.rstrip().endswith("\t0")]
    check("aucun message en erreur dans RabbitMQ (.dlq)", lambda: not errors or (_ for _ in ()).throw(AssertionError(errors)))


def outages():
    ines, c = login("ines@test.tn"), cities()
    day = at(1, 8).strftime("%Y-%m-%d")
    print("\n== Review arrete : reponses partielles")
    compose("stop", "review-service-1", "review-service-2")
    try:
        check("recherche sans les notes", lambda: wait_for(lambda: "review" in str(ok(call("GET", f"/api/rides?date={day}"))["unavailableSections"]), what="partiel"))
        check("Gateway : reponse de secours 503", lambda: wait_for(lambda: call("GET", "/api/reviews/hello").headers.get("X-Fallback") == "review-service", what="secours"))
    finally:
        compose("start", "review-service-1", "review-service-2")
    print("\n== Payment arrete pendant une annulation : l'evenement attend dans RabbitMQ")
    ride = ok(call("GET", f"/api/rides?departureCityId={c['Tunis']}&destinationCityId={c['Monastir']}"))["content"][0]["ride"]
    booking = ok(book(ines, ride["id"]), 201)["booking"]
    compose("stop", "payment-service")
    try:
        check("annulation acceptee, remboursement en attente", lambda: ok(call("DELETE", f"/api/bookings/{booking['id']}", token=ines))["refund"] == "PENDING")
        check("reservation impossible sans Payment, places rendues", lambda: book(ines, ride["id"]).status in (502, 503) and wait_for(lambda: ok(call("GET", f"/api/rides/{ride['id']}"))["availableSeats"] == ride["availableSeats"], what="places"))
    finally:
        compose("start", "payment-service")
    check("Payment relance : remboursement effectue", lambda: wait_for(lambda: next(x for x in ok(call("GET", "/api/payments/mine", token=ines)) if x["bookingId"] == booking["id"])["status"] == "REFUNDED", 120, "remboursement"))
    print("\n== Une copie de Booking et un Eureka arretes")
    compose("stop", "booking-service-1", "eureka-1")
    try:
        check("Booking repond toujours", lambda: wait_for(lambda: all(call("GET", "/api/bookings/hello").status == 200 for _ in range(8)), 60, "copie restante"))
    finally:
        compose("start", "eureka-1", "booking-service-1")
    check("les deux copies sont revenues", lambda: wait_for(lambda: len({call("GET", "/api/bookings/hello").raw for _ in range(12)}) == 2, 120, "retour"))


ready()
outages() if "--pannes" in sys.argv else journey()
finish()
