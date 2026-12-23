# Backend

| Dossier | Contenu |
| --- | --- |
| `docker-compose.yml` | Toute la plateforme |
| `.env.example` | Variables à fournir ; `scripts/init-env` crée `.env` |
| `infra/` | Realm Keycloak et données de démonstration |
| `campusride-common/` | Sécurité, appels HTTP, événements et erreurs communs |
| `gateway-service/`, `eureka-server/` | Entrée unique et annuaire |
| `user-service/`, `vehicle-driver-service/`, `ride-service/`, `booking-service/`, `payment-service/`, `review-service/` | Microservices Spring Boot |
| `recommendation-service/` | Microservice Python |
| `notification-service/` | Vide, remplacé par Recommendation |

Chaque service a son `Dockerfile`. Lancement et ports : [README principal](../README.md).
