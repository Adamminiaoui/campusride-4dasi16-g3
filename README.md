# CampusRide

Plateforme de covoiturage étudiant, **classe 4DASi16, groupe 3**. Un passager cherche un trajet, réserve et paie ; un conducteur fait vérifier sa voiture et publie ses trajets ; un administrateur vérifie, modère et suit les paiements.

Sept microservices (six en Spring Boot, un en Python), un site web, une Gateway, deux Eureka, Keycloak, RabbitMQ et une base par service. Tout démarre avec Docker Compose.

## Lancer

Prérequis : Docker Desktop, environ 8 Go de mémoire pour Docker, ports 8089, 8180, 8761, 8762 et 15672 libres.

```powershell
git clone https://github.com/Adamminiaoui/campusride-4dasi16-g3.git
cd campusride-4dasi16-g3
.\scripts\init-env.ps1
cd Backend
docker compose up -d --build
```

Sous Linux ou macOS : `sh scripts/init-env.sh`. Ouvrir ensuite **http://localhost:8089**. Détails, arrêt et dépannage : [docs/RUN.md](docs/RUN.md).

## Adresses

| Adresse | Contenu |
| --- | --- |
| http://localhost:8089 | Le site |
| http://localhost:8089/swagger-ui.html | API des sept services |
| http://localhost:8761 et http://localhost:8762 | Eureka (deux serveurs) |
| http://localhost:8180 | Keycloak (`admin`, mot de passe dans `Backend/.env`) |
| http://localhost:15672 | RabbitMQ (`campusride`, mot de passe dans `Backend/.env`) |

Seul le port 8089 sert l'application. Les services et les bases ne sont pas accessibles depuis la machine.

## Comptes de démonstration

Mot de passe commun : `DEMO_PASSWORD` dans `Backend/.env` (`Campus-2026` par défaut, usage local uniquement).

| Email | Rôles |
| --- | --- |
| amine@test.tn, ines@test.tn | Passager |
| sarra@test.tn, yassine@test.tn | Passager et conducteur |
| admin@campusride.tn | Administrateur |

Paiement simulé : carte `4242424242424242` acceptée, `4000000000000002` refusée.

## Services

| Service | Port interne | Base | Load balancing | Responsable |
| --- | --- | --- | --- | --- |
| Gateway | 8089 | – | – | Adam Miniaoui |
| Eureka | 8761, 8762 | – | – | Adam Miniaoui |
| User | 8081 | MySQL `user_db` | Random | Yesmine Chourou |
| Vehicle & Driver | 8082 | MySQL `vehicle_db` | Round robin | Ines Mzoughi |
| Ride | 8083 | MySQL `ride_db` | Round robin | Ahmed Aatrous |
| Booking | 8094, 8096 | MySQL `booking_db` | Random | Adam Miniaoui |
| Payment | 8085 | MySQL `payment_db` | Random | Aziz Soltani |
| Review | 8086, 8087 | MySQL `review_db` | Round robin | Amine Bel Haj |
| Recommendation (FastAPI) | 8088 | MongoDB | Random | Toute l'équipe |
| Keycloak | 8180 | MySQL `keycloak` | – | Toute l'équipe |

## Tester

```powershell
python tests/scenarios.py
```

Une centaine de contrôles, tous par le port 8089. Résultats et tests unitaires : [docs/TESTS.md](docs/TESTS.md).

## Documentation

- [Lancement et dépannage](docs/RUN.md)
- [Les 46 scénarios et où les voir](docs/SCENARIOS_STATUS.md)
- [Architecture et séquences finales](Documentation/Diagrams/ARCHITECTURE-FINALE.md)
- [Décisions](docs/DECISIONS.md), [changements de contrats](docs/CONTRACTS_CHANGES.md), [sécurité](docs/SECURITY.md)
- [État initial](docs/AUDIT.md) et [avancement](docs/PROGRESS.md)
- [Collection Postman](Documentation/CampusRide.postman_collection.json) et [realm Keycloak](Documentation/realm-campusride.json)

## Différences avec la validation 1

| Validation 1 | Version finale |
| --- | --- |
| Notification (Node.js) prévu | Recommendation (Python, FastAPI, MongoDB) |
| Jetons HS256 à secret partagé | Keycloak, jetons RS256, claim `iss` vérifié |
| Booking sur 8084, Gateway sur 8080 | Booking sur 8094 et 8096, Gateway sur 8089 |
| REST seul | REST par Eureka et événements RabbitMQ |
| Pages de test par service | Un seul site, menus selon le rôle |
| Services lancés à la main sur plusieurs PC | Docker Compose, un conteneur et un volume par élément |
| Spring Boot 3 | Spring Boot 4.0.10 (Review reste en 3.5) |

## Équipe

Yesmine Chourou, Ines Mzoughi, Ahmed Aatrous, Adam Miniaoui, Aziz Soltani et Amine Bel Haj. Encadrant : M. Ghassen Hamouda.
