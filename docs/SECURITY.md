# Sécurité

## En place
- **Keycloak** délivre les jetons. La Gateway et chaque service vérifient la signature, l'expiration et l'émetteur (`iss`). Review vérifie aussi l'audience.
- **Claim `iss`** : `http://localhost:8180/realms/campusride`, fixé par `KC_HOSTNAME`. Les clés publiques sont lues à l'adresse interne `keycloak:8080`.
- **Rôles** Keycloak (`PASSENGER`, `DRIVER`, `ADMIN`) convertis en rôles Spring. La Gateway contrôle `/api/admin/**` ; chaque service contrôle à nouveau.
- **Identité** prise dans le jeton, jamais dans le corps de la requête.
- **Jeton propagé** : dans l'en-tête des appels HTTP, et dans l'en-tête `Authorization` des messages RabbitMQ, où il est revérifié. S'il a expiré, l'événement est traité sans utilisateur, car il porte déjà les identifiants utiles.
- **`/internal/**`** : clé partagée obligatoire et aucune route dans la Gateway.
- **Carte bancaire** : simulée. Seuls les quatre derniers chiffres sont enregistrés.
- **Documents** : type réel du fichier vérifié ; accès réservé au propriétaire et à l'administrateur.
- **Conteneurs** : services sous un utilisateur non root ; seul 8089 est ouvert au réseau, les consoles restent sur la machine locale.
- **Secrets** : générés dans `Backend/.env`, ignoré par Git.

## Limites connues
| Limite | Pour une mise en production |
| --- | --- |
| HTTP sans chiffrement, Keycloak en mode `start-dev` | HTTPS et mode production |
| Une seule clé interne pour tous les services | Une identité par service |
| L'audience du jeton n'est vérifiée que par Review | La vérifier partout |
| Un même mot de passe pour toutes les bases | Un mot de passe par base |
| Jeton gardé dans `sessionStorage` | Cookie `HttpOnly` |
| Un jeton déjà délivré reste valide jusqu'à une heure après la désactivation du compte | Durée plus courte ou révocation |
| Les événements publiés par Review ne transportent pas le jeton | Passer Review sur la bibliothèque commune |
| Review renvoie directement ses entités JPA et écrit les traces d'erreur dans ses journaux | DTO et journalisation propre |
