# Recommendation Service

Service partagé de l'équipe, en **Python (FastAPI)**. Port interne 8088, nom Eureka `recommendation-service`, base **MongoDB**.

| Endpoint | Accès | Rôle |
| --- | --- | --- |
| `GET /api/recommendations` | Connecté | Trajets classés selon l'horaire, le prix, la note et les trajets passés |
| `GET /api/recommendations/drivers` | Connecté | Conducteurs actifs, vérifiés et bien notés |
| `GET /api/recommendations/popular-routes` | Public | Liaisons les plus réservées |

Il lit les événements RabbitMQ (trajets, réservations, véhicules, réputation) dans la file `recommendation.events.v1` et garde ses propres copies dans MongoDB. Il interroge les autres services par leur nom Eureka. Si l'un d'eux est en panne, la réponse est partielle et le signale.

Fichiers : `app.py` (API et classement), `events.py` (RabbitMQ), `store.py` (MongoDB).

Lancement : [README principal](../../README.md). Tests, depuis ce dossier :

```powershell
python -m venv .venv
.\.venv\Scripts\python -m pip install -r requirements.txt
.\.venv\Scripts\python -m pytest -q
```
