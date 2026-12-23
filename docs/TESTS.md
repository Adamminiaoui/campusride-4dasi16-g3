# Tests

Résultats obtenus le 23 décembre 2026 sous Windows 11, Docker Desktop, sur la version livrée.

## Bout en bout, par la Gateway

```powershell
python tests/scenarios.py
```

Crée de nouveaux comptes, publie, réserve, paie, annule, note, modère, puis vérifie les événements. Environ deux minutes.

```text
== Load balancing et Swagger
OK     bookings : 2 instances repondent
       ordre : 8094 8096 8096 8096 8096 8096 8094 8096 8096 8096 8096 8094
OK     reviews : 2 instances repondent
       ordre : 8086 8087 8086 8087 8086 8087 8086 8087 8086 8087 8086 8087
OK     aucun message en erreur dans RabbitMQ (.dlq)

110 reussis, 0 en echec
```

Sécurité vérifiée dans ce test : sans jeton 401, jeton modifié 401, rôle insuffisant 403, `/internal` par la Gateway 404, `/internal` sans clé 401 sur six services, compte désactivé 403.

## Pannes

```powershell
python tests/scenarios.py --pannes
```

Arrête puis relance des conteneurs.

```text
OK     recherche sans les notes
OK     Gateway : reponse de secours 503
OK     annulation acceptee, remboursement en attente
OK     reservation impossible sans Payment, places rendues
OK     Payment relance : remboursement effectue
OK     Booking repond toujours
OK     les deux copies sont revenues

7 reussis, 0 en echec
```

## Postman

```powershell
npx newman run Documentation/CampusRide.postman_collection.json
```

29 requêtes, 30 contrôles, 0 échec.

## Tests unitaires et d'intégration

Une fois, depuis la racine : `mvn -pl Backend/campusride-common -am install -DskipTests`. Puis `mvn -f Backend/<service>/pom.xml test`.

| Module | Tests | Échecs | Ignorés |
| --- | --- | --- | --- |
| user-service | 12 | 0 | 0 |
| vehicle-driver-service | 11 | 0 | 0 |
| ride-service | 6 | 0 | 0 |
| booking-service | 52 | 0 | 3 |
| payment-service | 115 | 0 | 0 |
| review-service | 156 | 0 | 3 |
| gateway-service | 4 | 0 | 0 |
| recommendation-service (`pytest`) | 8 | 0 | 0 |

Les tests ignorés demandent un RabbitMQ ou des services réels ; ces chemins sont couverts par le test de bout en bout.

## Site

Vu dans un navigateur, en largeur ordinateur et mobile : connexion des trois rôles, recherche, fiche, réservation payée, pages conducteur et administrateur. Swagger : les sept services s'affichent et appellent le port 8089.

Le jeton expiré est vérifié par un test unitaire de Recommendation, pas sur la plateforme complète.
