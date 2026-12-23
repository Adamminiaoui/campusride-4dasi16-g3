# Changements de contrats

À lire par chaque membre avant la soutenance. **À confirmer** par le responsable du service concerné.

## Tous les services
- Les jetons viennent de Keycloak (RS256). L'identifiant numérique est dans le claim `uid`, les rôles dans `realm_access.roles`. Les anciens jetons HS256 ne sont plus acceptés.
- `/internal/**` exige l'en-tête `X-Internal-Key` et répond 404 par la Gateway.
- Événements : JSON à plat `{type, version, eventId, occurredAt, ...}` et clé de routage terminée par `.v1`.
- Les anciennes pages `/crud`, `/booking-crud` et `/payment-ui` ne sont plus routées : le site les remplace.
- Chaque service répond sur `/api/<service>/hello` avec son port, pour voir le load balancing.

## Par service
| Service | Changement |
| --- | --- |
| User | `/api/auth/login` et `/register` passent par Keycloak. Ajouts internes : contact, avertissements, recherche par université |
| Vehicle & Driver | La liste des véhicules n'est plus publique. `/internal/vehicles/{id}/validity` renvoie des champs en plus ; `valid` et `seats` ne changent pas |
| Ride | Consomme aussi `booking.cancelled.v1` pour rendre les places. Ajouts internes : `active`, `stats`, liste par `ids` |
| Booking | Ajouts internes : `driver/{driverId}`, `driver-stats`, `stats`, `active`. `/dev/bookings` réservé à l'administrateur |
| Payment | N'appelle plus Booking pendant le paiement ni le remboursement d'une réservation (sinon la chaîne revient à Booking). Le CRUD est réservé à l'administrateur |
| Review | **MySQL au lieu de MariaDB** (script V003 adapté, V000 et V004 ajoutés). Ajout de `/internal/reviews/reputation` et `/internal/reviews/invitations?authorId=`. Un signalement accepté envoie un avertissement à User ; trois avertissements désactivent le compte. N'utilise plus `/dev/bookings` |
| Recommendation | Port 8088. Ajout de `/drivers` et `/popular-routes`. Base MongoDB |
