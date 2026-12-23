# Décisions

| Sujet | Choix | Raison |
| --- | --- | --- |
| Service partagé | Recommendation (Python, FastAPI) remplace Notification | Décision de l'équipe. Le dossier `notification-service` est vide et n'est pas lancé |
| Bases | MySQL 8.4 partout, y compris Keycloak ; MongoDB pour Recommendation | Un seul moteur SQL. Chaque service a sa base et ne lit jamais celle d'un autre |
| Asynchrone | RabbitMQ, un exchange topic `campusride.events` | Un message attend si le consommateur est arrêté |
| Fiabilité | Outbox à l'envoi, `eventId` mémorisé à la réception, file `.dlq` après trois essais | Ni perte silencieuse ni double effet |
| Code commun | Bibliothèque `campusride-common` (sécurité, appels HTTP, événements, erreurs) | Même comportement dans cinq services. Review garde le sien |
| Entrée | Tout par la Gateway 8089 ; `/internal/**` n'est routé nulle part | Une seule porte à protéger |
| Disjoncteur | Fenêtre de 4 appels, ouverture à 50 % d'échecs pendant 10 s, délai de **8 s** | Un service attend lui-même un partenaire en panne 3 s : à 3 s, la Gateway couperait les réponses partielles |
| Panne d'un partenaire | Lectures : réponse partielle avec `unavailableSections`. Écritures : 503 | Une page reste utile ; une écriture n'est jamais à moitié faite |
| Réservation | Places prises, puis paiement, puis confirmation ; places rendues si le paiement échoue | Pas de transaction répartie |
| Connexion | Le site appelle User, qui appelle Keycloak | Le navigateur ne connaît que le port 8089 |
| Port de Recommendation | 8088 au lieu de 8087 | 8087 est la seconde copie de Review |
| Port de Keycloak | 8180 | 8080 est souvent occupé |
| Site | HTML, CSS et JavaScript sans framework, servi par nginx | Prévu par le rapport ; rien à compiler |
