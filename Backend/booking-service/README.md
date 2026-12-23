# Booking Service

> **Version finale.** Ce service tourne avec Docker Compose et s'utilise par la Gateway (http://localhost:8089). Lancement : [README principal](../../README.md). Endpoints et événements : [scénarios](../../docs/SCENARIOS_STATUS.md). Le texte ci-dessous décrit l'étape précédente du projet.

**Responsable : Adam Miniaoui.** Java 17, Spring Boot 4.0.10, Spring Cloud 2025.1.5. Ports **8094** et **8096**, nom Eureka **booking-service**.

Le profil `crud` propose une interface locale pour les tables `bookings` et `booking_status_history` dans `booking_db`. JWT, Gateway, Ride, Payment, Notification et Cancellation restent a integrer.

Le parcours passager autonome est accessible sur http://localhost:8094/crud avec le profil `crud`. Il utilise des trajets et passagers fictifs selectionnes par nom. Une reservation cree un statut PENDING et son historique ; le prix est calcule depuis le trajet fictif. La page technique CRUD des deux tables reste sur `/crud/tables`.

Le passager de test peut modifier les places d'une reservation PENDING ou supprimer celle-ci avec son historique. La suppression physique sert uniquement a cet atelier ; l'annulation et le remboursement du vrai parcours restent a implementer. Modifier les places recalcule le prix mais ne change pas le statut ni l'historique.

Ce test ne simule ni paiement, ni annulation, ni decompte partage des places : le nombre de places indique est seulement la capacite de chaque trajet fictif. L'authentification JWT n'est pas appliquee. Les verifications de doublon utilisent les donnees locales et ne constituent pas une garantie contre les requetes simultanees. Le profil `crud` n'a pas besoin d'Eureka ; definir `BOOKING_EUREKA_ENABLED=true` si vous souhaitez l'enregistrer pendant le test.

## Lancement simple

1. Demarrer MySQL (ou le module MySQL de XAMPP) sur 3306, et creer `booking_db` dans phpMyAdmin si elle n'existe pas.
2. Copier `application-local.properties.example` vers `application-local.properties` dans ce dossier et renseigner la connexion. Le fichier local est ignore par Git. Le compte cible est `booking_svc`, limite a cette base.
3. Depuis la racine du depot :

```bash
mvn -pl Backend/eureka-server,Backend/booking-service -am verify
```

4. Demarrer Eureka, puis les deux instances Booking dans trois terminaux :

```bash
java -jar Backend/eureka-server/target/eureka-server-0.1.0-SNAPSHOT.jar
```

```bash
java -jar Backend/booking-service/target/booking-service-0.1.0-SNAPSHOT.jar --server.port=8094 --spring.profiles.active=crud
```

```bash
java -jar Backend/booking-service/target/booking-service-0.1.0-SNAPSHOT.jar --server.port=8096 --spring.profiles.active=crud
```

5. Ouvrir **http://localhost:8094/crud**. Dans phpMyAdmin, ouvrir `booking_db` : JPA cree les deux tables au demarrage (`ddl-auto=update`). Les donnees persistent apres redemarrage.

Sur ce poste, le module MySQL de XAMPP utilise MariaDB 10.4.32. Les verifications HTTP locales utilisent ce serveur et le pilote MySQL ; elles ne constituent pas une validation sur MySQL 8. La configuration cible reste une base MySQL booking_db.

Dans IntelliJ : choisir `BookingApplication`, puis **Run > Edit Configurations > Active profiles : crud** ; ou ajouter `--spring.profiles.active=crud` dans **Program arguments**. Arreter la copie deja lancee sur 8094 avant Run.

Sans fichier local, la connexion utilise `BOOKING_DB_URL`, `BOOKING_DB_USERNAME`, `BOOKING_DB_PASSWORD` (defaut : localhost:3306/booking_db, booking_svc, mot de passe vide). Ne pas versionner les secrets. Le script facultatif `scripts/Initialize-BookingDatabase.ps1` prepare un compte dedie sur un serveur neuf et ne remplace pas un compte existant. Pour cette demonstration XAMPP, une connexion locale peut etre utilisee ; root ne convient pas a l'integration d'equipe.

## Utilisation

- **Reservations** : creer, lister/rechercher, modifier et supprimer. Exemple : trajet 101, conducteur 2, passager 7, places 2, prix total 24.50, statut PENDING, auteur 7.
- **Historique des statuts** : choisir une reservation, consulter, ajouter, modifier ou supprimer une entree.
- La creation ajoute une ligne initiale (`previousStatus=null`). Chaque changement de statut ajoute une ligne dans la **meme transaction** ; modifier d'autres champs n'ajoute pas de ligne.
- Supprimer Booking supprime son historique. Une entree n'est accessible que sous sa propre reservation.
- Dates UTC ISO 8601 sans suffixe de fuseau (`LocalDateTime`). Les dates de Booking sont generees ; une date facultative peut etre saisie pour l'historique.

Champs Booking : `id`, `rideId`, `driverId`, `passengerId`, `seats`, `totalPrice` (BigDecimal), `status`, `createdAt`.
Champs historique : `id`, `bookingId`, `previousStatus`, `newStatus`, `changedBy`, `changedAt`.
Identifiants Long ; statuts PENDING, CONFIRMED, CANCELLED, COMPLETED.

## Contrat du CRUD local

Ces endpoints ne sont actifs qu'avec `crud`, sans login, sur **127.0.0.1** par defaut. L'interface est servie par Booking et utilise des URL relatives ; aucun serveur frontend ni CORS supplementaire n'est necessaire.

| Methode | Endpoint | Resultat |
| --- | --- | --- |
| GET | `/dev/bookings` | Liste par ID decroissant (200) |
| POST | `/dev/bookings` | Creation avec historique initial (201 + Location) |
| GET | `/dev/bookings/{id}` | Detail (200) |
| PUT | `/dev/bookings/{id}` | Modification et trace du changement de statut (200) |
| DELETE | `/dev/bookings/{id}` | Suppression physique avec historique (204) |
| GET | `/dev/bookings/{bookingId}/history` | Historique par date puis ID croissants (200) |
| POST | `/dev/bookings/{bookingId}/history` | Ajout manuel (201 + Location) |
| GET | `/dev/bookings/{bookingId}/history/{historyId}` | Detail (200) |
| PUT | `/dev/bookings/{bookingId}/history/{historyId}` | Modification manuelle (200) |
| DELETE | `/dev/bookings/{bookingId}/history/{historyId}` | Suppression d'une entree (204) |

Corps POST/PUT Booking :

```json
{"rideId":101,"driverId":2,"passengerId":7,"seats":2,"totalPrice":24.50,"status":"PENDING","changedBy":7}
```

Corps POST/PUT historique :

```json
{"previousStatus":"PENDING","newStatus":"CONFIRMED","changedBy":7,"changedAt":null}
```

`changedAt` absent/null utilise l'heure serveur ; `previousStatus` absent/null represente une creation. Les deux statuts doivent differer. Identifiants positifs, places >= 1, prix >= 0 avec deux decimales maximum ; conducteur et passager differents. Erreurs 400 (entree invalide), 404 (introuvable), 409 (conflit SQL), au format `{status,error,message,timestamp}`.

L'auteur et le prix sont saisis par le testeur. Les modifications manuelles de l'historique ne changent pas Booking. Cet atelier accepte les quatre statuts sans validation du cycle metier, ni disponibilite, paiement, remboursement ou unicite des reservations actives. Le futur workflow utilisera le JWT et Ride pour l'identite et le prix. L'edition de l'historique et la suppression physique sont reservees a la demonstration ; le contrat public `/api/bookings/**` du rapport, ou DELETE signifie annuler, reste distinct.

## Endpoints internes (fournisseurs)

Appeles par les autres services, **jamais par la Gateway** (aucune route `/internal/**` : la Gateway repond 404). Chaque appel doit envoyer l'en-tete `X-Internal-Key` ; sans valeur correcte la reponse est 401 au format commun. La cle vient de la variable `INTERNAL_API_KEY` (meme nom que Review) ou de `booking.internal-key` dans `application-local.properties` ; si elle n'est pas definie, tous les appels `/internal/**` sont refuses. Ces endpoints suivent la regle des feuilles (D4) : ils lisent uniquement `booking_db` et n'appellent aucun service. Ils demandent le profil `crud` (base de donnees).

### GET `/internal/bookings/eligibility?rideId=&authorId=&targetId=` (Review W-S1)

Contrat **propose par Booking, a consigner dans docs/CONTRATS.md**. Toujours 200 : c'est Review qui decide. Cote Review : `BOOKING_ELIGIBILITY_POINTER=/eligible`.

```json
{"eligible":true,"rideId":7,"authorRole":"PASSENGER","targetRole":"DRIVER","reason":null}
```

Un avis est permis entre le conducteur d'un trajet et l'un de ses passagers, dans les deux sens, quand la reservation de ce passager est COMPLETED. Sinon `eligible=false` et `reason` vaut :

| reason | Cas |
| --- | --- |
| `SAME_USER` | auteur = cible |
| `NOT_PARTICIPANT` | l'un des deux n'a pas participe au trajet (ou trajet sans reservation) |
| `PASSENGER_TO_PASSENGER` | deux passagers (A CONFIRMER avec l'equipe) |
| `BOOKING_NOT_COMPLETED` | reservation du passager encore PENDING ou CONFIRMED |
| `BOOKING_CANCELLED` | la seule reservation du passager est annulee |

`authorRole`/`targetRole` valent `PASSENGER`, `DRIVER` ou `null`. Si un passager a plusieurs reservations sur le trajet, la meilleure compte (COMPLETED d'abord). Erreurs : 400 (parametre manquant, non numerique ou non positif), 401 (cle absente ou invalide).

Test Postman, directement sur le service (pas sur 8089) : demarrer avec `INTERNAL_API_KEY` defini, puis `GET http://localhost:8094/internal/bookings/eligibility?rideId=7&authorId=12&targetId=20` avec l'en-tete `X-Internal-Key`. Attendu : 401 sans en-tete, 200 avec.

## Verification

```bash
mvn -pl Backend/booking-service -am verify
npm exec --yes --package=newman -- newman run Backend/booking-service/api/booking-crud.postman_collection.json
```

Six tests JPA utilisent H2 uniquement en scope test : persistance/trace, CRUD historique, isolation par reservation, suppression associee, rollback si l'historique echoue, transition identique rejetee. H2 n'est pas inclus dans le JAR executable.
Six tests HTTP couvrent `/internal/bookings/eligibility` : cle absente ou fausse (401), parametres invalides (400), avis conducteur/passager dans les deux sens, chaque motif de refus et la nouvelle reservation apres une annulation.
La collection Postman couvre 20 requetes sur le vrai service et nettoie ses donnees a la fin. Elle peut aussi etre importee et lancee dans Postman.

## Eureka seul

Sans profil, Booking demarre comme avant sans base :

```bash
java -jar Backend/booking-service/target/booking-service-0.1.0-SNAPSHOT.jar
```

Le dashboard http://localhost:8761 affiche BOOKING-SERVICE, UP. `PORT` et `EUREKA_SERVER_URL` permettent de changer le port ou le serveur. Deuxieme instance de demonstration : ajouter `--server.port=8096`.

La configuration reste locale jusqu'a l'integration du Config Server. Le futur frontend de l'equipe utilisera la Gateway.
