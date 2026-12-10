# Ride Service

**Responsable : Ahmed Aatrous.** Java 17, Spring Boot 4.0.10, Spring Cloud 2025.1.5. Port **8083**, nom Eureka **ride-service**, base **ride_db** (compte `ride_svc`).

- Sans profil : le service demarre sans base et s'enregistre sur Eureka.
- Profil `crud` : en plus, CRUD local de la table de reference `cities` (id, name, governorate) et interface sur **http://localhost:8083/crud**.

## Lancer le CRUD des villes

1. Demarrer MySQL (XAMPP) sur 3306. Dans phpMyAdmin > SQL :
   ```sql
   CREATE DATABASE IF NOT EXISTS ride_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER IF NOT EXISTS 'ride_svc'@'localhost' IDENTIFIED BY 'VotreMotDePasse';
   GRANT ALL PRIVILEGES ON ride_db.* TO 'ride_svc'@'localhost';
   ```
2. Copier `application-local.properties.example` en `application-local.properties` (meme dossier) et mettre le mot de passe. Ce fichier est ignore par Git.
3. IntelliJ : Run > Edit Configurations > RideApplication > Active profiles : `crud`. Lancer.
4. Ouvrir http://localhost:8083/crud. Les 24 villes de `data.sql` sont chargees au premier demarrage (INSERT IGNORE : pas de doublon au redemarrage).

## Endpoints du CRUD local (profil crud uniquement, sans JWT)

| Methode | Endpoint | Resultat |
| --- | --- | --- |
| GET | `/dev/cities` | Liste triee par nom (200) |
| GET | `/dev/cities/{id}` | Detail (200, 404) |
| POST | `/dev/cities` | Creation (201 + Location, 400, 409 nom deja pris) |
| PUT | `/dev/cities/{id}` | Modification (200, 400, 404, 409) |
| DELETE | `/dev/cities/{id}` | Suppression (204, 404) |

Corps : `{"name":"Hammamet","governorate":"Nabeul"}`. Erreurs au format `{status,error,message,timestamp}`.

Le contrat public `GET /api/cities` (via la Gateway) reste a implementer separement. Les noms de champs JSON `name` / `governorate` et la liste des villes sont A CONFIRMER AVEC L'EQUIPE.

## Endpoints internes (profil crud, appels entre services)

Proteges par l'en-tete `X-Internal-Key` : sans cle ou avec une mauvaise cle, reponse 401. Jamais routes par la Gateway.
La cle se donne par la variable d'environnement `INTERNAL_KEY` (ou `campusride.internal-key=` dans
`application-local.properties`). Elle n'est jamais commitee. Sans cle configuree, tout `/internal/**` repond 401.

| Methode | Endpoint | Resultat | Consommateurs |
| --- | --- | --- | --- |
| GET | `/internal/rides/{id}` | Trajet (200), cle absente (401), introuvable (404), id non numerique (400) | Booking, Review |
| GET | `/internal/rides?ids=1,2,3` | Liste triee par id (200). Doublons ignores, ids inconnus absents de la liste. 400 si ids absent, vide, non numerique, negatif ou plus de 100 | Payment, Review |
| GET | `/internal/rides/active?driverId=` ou `?vehicleId=` | Trajets non clotures (PUBLISHED ou FULL), tries par depart ; liste vide si aucun (200). 400 si aucun critere ou les deux | User (U-B1), Vehicle & Driver (V-S2) |

| PUT | `/internal/rides/{id}/seats` | Corps `{"delta":-2}` = reserver 2 places, `{"delta":2}` = les liberer. 200 + trajet a jour (FULL a 0 place, PUBLISHED sinon). 400 delta absent ou 0 ; 404 ; 409 `RIDE_FULL`, `RIDE_CLOSED`, `RIDE_DEPARTED`, `SEATS_OVERFLOW` | Booking |
| PUT | `/internal/rides/{id}/status` | Corps `{"status":"CANCELLED","driverId":11}` ou `COMPLETED`. 200 (rejouable : meme demande = 200 sans effet). 400 autre statut ; 403 pas le conducteur ; 404 ; 409 `RIDE_CLOSED` (definitif), `RIDE_NOT_DEPARTED` (cloture avant le depart) | Booking |

Places et statut : chaque ecriture est une seule requete `UPDATE` conditionnelle. Deux reservations simultanees de la
derniere place ne reussissent pas toutes les deux (teste : 5 demandes en parallele -> 1 x 200, 4 x 409). Pas de
`SELECT ... FOR UPDATE` : sa syntaxe differe entre MySQL et MariaDB (XAMPP). Liberer des places sur un trajet annule ou
termine repond 200 sans effet, pour que la compensation de Booking n'echoue jamais. Format des corps A CONFIRMER AVEC LE
MEMBRE 4. Attention : un PUT /seats rejoue deux fois reserve deux fois ; Booking ne doit le relancer qu'apres un echec.

"Actif" = PUBLISHED ou FULL, meme si l'heure de depart est passee : tant que le conducteur n'a pas cloture le trajet,
on ne supprime ni son compte ni son vehicule.

Reponse : `{"id":1,"driverId":11,"vehicleId":4,"departureCityId":1,"departureCity":"Tunis","destinationCityId":12,
"destinationCity":"Sousse","meetingPoint":"...","departureTime":"2026-12-20T08:00:00","pricePerSeat":12.500,
"totalSeats":4,"availableSeats":3,"status":"PUBLISHED"}`. Noms des champs A CONFIRMER AVEC L'EQUIPE
(recommendation-service attend `fromCityId` / `toCityId` / `price`) : ils sont definis uniquement dans `RideResponse`.

## Eureka

`EUREKA_SERVER_URL` change le serveur ; `PORT` change le port. Si le dashboard affiche une mauvaise IP : `--eureka.instance.ip-address=<IP LAN>`.
