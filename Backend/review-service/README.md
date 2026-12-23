# CampusRide · Review Service

> **Version finale.** Ce service tourne avec Docker Compose et s'utilise par la Gateway (http://localhost:8089). Lancement : [README principal](../../README.md). Endpoints et événements : [scénarios](../../docs/SCENARIOS_STATUS.md). Le texte ci-dessous décrit l'étape précédente du projet. Review utilise désormais **MySQL** : le script V003 a été adapté.

**Amine Bel Haj — AWD** · Java 17 · Spring Boot 3.5.16 · Spring Cloud 2025.0.3 · MariaDB · RabbitMQ

Review gère les avis, la réputation et la modération. Le [compte rendu individuel](docs/AWD.md) présente les sept fonctionnalités, les preuves de validation et les contrats partenaires attendus.

## Démarrage local

Depuis la racine du dépôt, utiliser un JDK 17 et Maven 3.9. Les commandes suivantes ciblent uniquement le module Review. Vérifier que le port 8086 est libre avant de lancer une instance.

1. Préparer une base MariaDB dédiée contenant les tables métier `reviews`, `reports` et `reputations`. Renseigner `DB_URL`, `DB_USER` et `DB_PASSWORD` dans l’environnement du processus. Garder `DB_DDL_AUTO=validate`. Le compte applicatif partagé doit avoir des droits limités.
2. Pour la messagerie, sauvegarder le schéma et les données puis appliquer manuellement les migrations manquantes dans l’ordre [V001](src/main/resources/db/migration/V001__review_invitations.sql), [V002](src/main/resources/db/migration/V002__review_reputation_outbox.sql), [V003](src/main/resources/db/migration/V003__review_account_state.sql). Ces scripts étendent une base métier existante. V003 dépend de V001. La base locale de la validation a déjà reçu les trois migrations.
3. Configurer l’identité, les partenaires et RabbitMQ selon le tableau ci-dessous. Pour les événements, prévoir un exchange topic durable et les files des abonnés avant la première publication.
4. Compiler puis choisir **une seule** commande de lancement.

```powershell
Set-Location Backend/review-service
mvn package
java -jar target/review-service-0.1.0-SNAPSHOT.jar --spring.profiles.active=c1,c2,c3
```

Pour exécuter les fonctionnalités synchrones seules, lancer le JAR sans profils supplémentaires.

```powershell
java -jar target/review-service-0.1.0-SNAPSHOT.jar
```

Le profil normal sans `c3` n’applique pas la projection locale des désactivations. Activer les trois profils sur toutes les instances destinées à la validation complète. L’interface se trouve sur [localhost:8086/reviews.html](http://localhost:8086/reviews.html) et les opérations REST sont décrites dans [Swagger UI](http://localhost:8086/swagger-ui.html). La page lit le jeton éventuel dans `sessionStorage` sous `access_token`. Elle ne réalise pas la connexion Keycloak.

### Variables et dépendances

| Paramètres | Usage |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT` | Par défaut, MariaDB locale sur 3306, base `review_db`, port HTTP 8086. Remplacer les paramètres locaux en environnement partagé. |
| `JWT_ISSUER_URI`, `JWT_AUDIENCE`, `JWT_USER_ID_CLAIM` | Issuer OIDC joignable, audience attendue et identifiant numérique positif. Le claim est `sub` par défaut. Si Keycloak utilise un UUID, fournir un claim numérique dédié. |
| `BOOKING_URL`, `INTERNAL_API_KEY`, `BOOKING_ELIGIBILITY_POINTER` | A1 et C1 utilisent l’API interne Booking avec `X-Internal-Key` et le pointeur `/eligible`. Conserver ce pointeur pour les contrôles du DTO standard. |
| `USER_URL`, `VEHICLE_DRIVER_URL`, `RIDE_URL` | A2 et B2 peuvent résoudre leurs partenaires via Eureka. B1 exige une URL Ride et la clé interne. Fournir des URL de base sans chemin Gateway. |
| `B1_BOOKING_CRUD_ENABLED`, `B2_BOOKING_CRUD_ENABLED` | Les deux valeurs sont fausses par défaut. Réserver leur activation à une démonstration isolée et autorisée sur une liste Booking exhaustive. B1 nécessite alors aussi `BOOKING_URL`. |
| `SPRING_RABBITMQ_HOST`, `SPRING_RABBITMQ_PORT`, `SPRING_RABBITMQ_USERNAME`, `SPRING_RABBITMQ_PASSWORD`, `SPRING_RABBITMQ_VIRTUAL_HOST` | Connexion à un broker dédié. L’exchange commun est `campusride.events`, personnalisable par `C1_EXCHANGE`. |
| `FRONTEND_ORIGIN`, `GATEWAY_ORIGIN` | Origines CORS autorisées. Les valeurs du groupe sont dans [application.properties](src/main/resources/application.properties). |

Eureka est actif en mode normal. Les valeurs réseau du groupe sont propres au réseau de validation. Adapter au besoin `eureka.client.service-url.defaultZone`, `eureka.instance.ip-address` et `eureka.instance.instance-id` ensemble. Vérifier les routes administratives dans la Gateway avant d’utiliser le port 8089. Les appels internes restent directs.

Pour une démo locale sans Keycloak, employer uniquement des données jetables, le profil `demo` seul et l’option `--eureka.client.enabled=false`. Le serveur est limité à la boucle locale, l’administration est refusée et Booking est simulé. L’identité locale par défaut vaut 1. Ne pas exposer cette instance via proxy. Cette démo ne valide ni les échanges partenaires ni RabbitMQ.

## API et sécurité

Les requêtes protégées utilisent `Authorization: Bearer <jeton>`. Le décodeur vérifie signature, issuer, expiration, sujet et audience. Les rôles proviennent de `roles` ou `realm_access.roles`. Un jeton absent ou invalide sur une route protégée donne 401, un rôle insuffisant donne 403.

| Méthode et chemin | Droit | Fonction |
|---|---|---|
| GET `/api/reviews/user/{userId}` | Public | Avis visibles |
| GET `/api/reviews/reputation/{userId}` | Public | Moyenne visible et nombre d’avis |
| POST `/api/reviews` | Authentifié, éligible | [A1](docs/A1.md) |
| GET `/api/reviews/{id}` | Authentifié | Avis masqué accessible uniquement à son auteur |
| PUT et DELETE `/api/reviews/{id}` | Auteur | Modifier ou supprimer |
| POST `/api/reviews/{id}/report` | Authentifié | Signaler un avis |
| GET `/api/admin/reports?status=OPEN` | ADMIN | Filtrer les signalements |
| GET et PUT `/api/admin/reports/{id}` | ADMIN | [A2](docs/A2.md) et modération |
| GET `/api/admin/reviews/rides/{rideId}/summary` | ADMIN | [B1](docs/B1.md) |
| GET `/api/admin/drivers/{driverId}/reliability` | ADMIN | [B2](docs/B2.md) |
| PUT `/api/admin/reviews/{id}/restore` | ADMIN, profil c2 | Restaurer un avis masqué |

Exemple de création sur un trajet éligible, avec une cible distincte de l’auteur du JWT.

```json
{"rideId":10,"targetUserId":5,"rating":4,"comment":"Trajet agréable"}
```

Une note vaut entre 1 et 5. Le commentaire est limité à 500 caractères. Le triplet trajet, auteur et destinataire est unique. La modération passe de OPEN à ACCEPTED ou DISMISSED. Seuls les avis visibles contribuent à la moyenne, arrondie à deux décimales. Les transactions enregistrent les changements et les messages sortants dans la même base.

## Tests et démonstration

Depuis `Backend/review-service`, `mvn verify` exécute la suite et construit le JAR. Les trois tests RabbitMQ sont conditionnels. Pour les activer, suivre le [bloc PowerShell de C3](docs/C3.md#démonstration-reproductible) avec Docker et utiliser `mvn verify` à la place de `mvn test` pour produire aussi le JAR. Les ports `C1_TEST_PORT`, `C2_TEST_PORT`, `C3_TEST_PORT` désignent le même broker local neuf. C3 exige également `C3_DB_PORT` et `C3_TEST_PASSWORD` pour une base jetable `c3_test`. Ne jamais diriger les tests vers une base métier.

Contrôler le résumé Maven et les trois rapports `target/surefire-reports/*Rabbit*IntegrationTest.txt`. La validation de référence a donné **154 tests, 0 échec, 0 erreur, 0 ignoré**. Sans les variables de test, les scénarios RabbitMQ peuvent être ignorés.

Importer les collections [A1](docs/A1.postman_collection.json), [A2](docs/A2.postman_collection.json), [B1](docs/B1.postman_collection.json), [B2](docs/B2.postman_collection.json) et [C1–C3](docs/C1-C3.postman_collection.json). Conserver `reviewJwt`, `userJwt` et `adminJwt` dans un environnement privé. Renseigner les identifiants des fixtures. Les POST nécessitent une autorisation explicite dans la collection. Les contrôles HTTP de C1–C3 complètent les preuves AMQP décrites dans [C1](docs/C1.md), [C2](docs/C2.md) et [C3](docs/C3.md).

Le [rapport de validation historique](docs/rapport-validation.md) concerne une version antérieure. Utiliser le [bilan AWD](docs/AWD.md) pour cette livraison.
