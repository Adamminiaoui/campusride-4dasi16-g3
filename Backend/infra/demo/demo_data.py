"""Donnees de demonstration, creees en passant par la Gateway comme un vrai utilisateur. Relancer ne cree pas de doublon."""
import time
from datetime import datetime, timedelta

from client import at, book, call, cities, login, ok, publish, ready, verified_vehicle

ready()
sarra = login("sarra@test.tn")
if ok(call("GET", "/api/vehicles/me", token=sarra)):
    print("Donnees deja presentes, rien n'est ajoute.")
    raise SystemExit
admin, yassine, amine, ines = (login(e) for e in ("admin@campusride.tn", "yassine@test.tn", "amine@test.tn", "ines@test.tn"))
c = cities()
rio = verified_vehicle(sarra, admin, "210 TUN 4821", "Kia", "Rio", "Blanche")
polo = verified_vehicle(yassine, admin, "198 TUN 7703", "Volkswagen", "Polo", "Grise")

now = datetime.now()
done = ok(publish(sarra, rio, c["Tunis"], c["Bizerte"], now + timedelta(seconds=50), 9, 3, "Station Bab Saadoun"))
rides = [ok(publish(*r)) for r in (
    (sarra, rio, c["Tunis"], c["Sousse"], at(1, 8), 18, 3, "Station Moncef Bey"),
    (sarra, rio, c["Sousse"], c["Tunis"], at(1, 17, 30), 18, 3, "Gare de Sousse"),
    (sarra, rio, c["Tunis"], c["Nabeul"], at(2, 7, 45), 10.5, 3, "Station Bab Alioua"),
    (yassine, polo, c["Tunis"], c["Sousse"], at(1, 9, 15), 15, 4, "Parking de l'ENIT"),
    (yassine, polo, c["Ariana"], c["Sfax"], at(2, 6, 30), 32, 4, "ESPRIT, entree principale"),
    (yassine, polo, c["Tunis"], c["Monastir"], at(3, 14), 20, 4, "Station Moncef Bey"))]
for token, ride, seats in ((amine, done, 1), (ines, done, 1), (amine, rides[0], 1), (ines, rides[3], 2), (ines, rides[4], 1)):
    ok(book(token, ride["id"], seats))
print("Vehicules, trajets et reservations crees. Un premier trajet se termine dans une minute.")
time.sleep(max(0, 52 - (datetime.now() - now).total_seconds()))
ok(call("POST", f"/api/bookings/ride/{done['id']}/complete-ride", token=sarra))
for token, rating, comment in ((amine, 5, "Conduite calme, départ à l'heure."), (ines, 4, "Trajet agréable.")):
    ok(call("POST", "/api/reviews", {"rideId": done["id"], "targetUserId": 2, "rating": rating, "comment": comment}, token))
print("Donnees de demonstration pretes.")
