# CRUD Remboursements — payment-service

> **AVERTISSEMENT — EXERCICE TEMPORAIRE HORS CONTRAT**
>
> Ces endpoints ont été créés dans le cadre d'un atelier CRUD pédagogique.
> Ils ne font **pas** partie du contrat d'API officiel du payment-service CampusRide.
> Ils ne sont **pas** sécurisés (pas de JWT, pas de X-Internal-Key).
> La logique de remboursement réelle sera implémentée dans une phase ultérieure.
> **Ne pas déployer en production sans sécurisation complète.**

---

## Objectif

Implémenter les opérations CRUD de base sur la ressource `Refund` (remboursement),
stockée dans la table `refunds` de la base `payment_db` sur XAMPP (MariaDB).

---

## Prérequis

| Prérequis | Détail |
|---|---|
| **XAMPP** | MariaDB démarré, port 3306 |
| **Base de données** | `payment_db` créée dans phpMyAdmin |
| **Utilisateur MySQL** | `root` sans mot de passe (XAMPP local uniquement) |
| **Variable d'environnement** | Aucune requise pour `root` vide (voir `application.properties`) |
| **Java** | 17+ (OpenJDK Temurin recommandé) |
| **Port** | 8085 |

---

## Lancement de l'application

Depuis le dossier `payment-service/`, avec IntelliJ IDEA :

```
Run > PaymentServiceApplication
```

Ou en ligne de commande (si Maven est dans le PATH) :

```bash
mvn spring-boot:run
```

> **Note** : Les erreurs de connexion Eureka vers `10.95.213.175:8761` sont
> sans gravité si le serveur Eureka n'est pas lancé. L'application démarre
> normalement en mode dégradé (Eureka client retente en arrière-plan).

---

## Endpoints

| Méthode | URL | Description | Code succès | Codes erreur |
|---|---|---|---|---|
| `POST` | `/api/refunds` | Créer un remboursement | `201 Created` | `400`, `409` |
| `GET` | `/api/refunds` | Lister tous les remboursements | `200 OK` | — |
| `GET` | `/api/refunds/{id}` | Obtenir un remboursement par id | `200 OK` | `400`, `404` |
| `PUT` | `/api/refunds/{id}` | Modifier amount et reason | `200 OK` | `400`, `404` |
| `DELETE` | `/api/refunds/{id}` | Supprimer un remboursement | `204 No Content` | `404` |

---

## Exemples de requêtes et réponses

### POST /api/refunds

**Requête :**
```json
{
  "paymentId": 1,
  "amount": 25.50,
  "reason": "Trajet annulé"
}
```

**Réponse 201 :**
```json
{
  "id": 1,
  "paymentId": 1,
  "amount": 25.50,
  "reason": "Trajet annulé",
  "refundedBy": null,
  "refundedAt": "2026-11-26T21:00:00"
}
```

**Header :** `Location: http://localhost:8085/api/refunds/1`

---

### GET /api/refunds

**Réponse 200 :**
```json
[
  {
    "id": 1,
    "paymentId": 1,
    "amount": 25.50,
    "reason": "Trajet annulé",
    "refundedBy": null,
    "refundedAt": "2026-11-26T21:00:00"
  }
]
```

> À CONFIRMER AVEC L'ÉQUIPE : pagination non implémentée (format non défini).

---

### GET /api/refunds/{id}

**Réponse 200 :** (même format que POST)

**Réponse 404 :**
```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Aucun remboursement trouvé avec l'identifiant 9999",
  "timestamp": "2026-11-26T21:00:00"
}
```

---

### PUT /api/refunds/{id}

**Requête :**
```json
{
  "paymentId": 1,
  "amount": 20.00,
  "reason": "Montant corrigé"
}
```

> Note : `paymentId` dans le corps est ignoré (le paymentId est immutable).

**Réponse 200 :** (montant mis à jour)

---

### DELETE /api/refunds/{id}

**Réponse 204 :** (corps vide)

---

## Format d'erreur

Toutes les erreurs respectent ce format JSON :

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Données invalides — amount : Le montant doit être strictement positif",
  "timestamp": "2026-11-26T21:00:00"
}
```

| Champ | Type | Description |
|---|---|---|
| `status` | Integer | Code HTTP |
| `error` | String | Libellé HTTP standard |
| `message` | String | Message en français, sans détail technique |
| `timestamp` | String | ISO 8601 |

### Codes d'erreur

| Code | Cause |
|---|---|
| `400` | Corps invalide (validation), JSON mal formé, identifiant non numérique |
| `404` | Remboursement introuvable |
| `409` | Doublon : un remboursement existe déjà pour ce paymentId |
| `500` | Erreur interne (détail uniquement dans les logs serveur) |

---

## Format des dates

Les dates sont en **ISO 8601** : `"2026-11-26T21:00:00"` (sans timestamp Unix).
Configuré via `spring.jackson.datatype.datetime.write-dates-as-timestamps=false` (Spring Boot 4 / Jackson 3).

---

## Points « À CONFIRMER AVEC L'ÉQUIPE »

| Point | Détail |
|---|---|
| **Colonne `paymentId`** | Choix de lier par colonne simple (pas de FK JPA) car l'entité Payment n'existe pas encore. À revoir quand Payment sera implémenté. |
| **Précision de `amount`** | DECIMAL(10,2) choisi par défaut. À confirmer selon les montants réels attendus. |
| **Pagination sur GET /api/refunds** | Non implémentée : le format de pagination de l'équipe n'est pas défini. |
| **Existence de ces endpoints** | Ces endpoints CRUD sont temporaires. Le contrat d'API officiel est à définir. |
| **`refundedBy`** | Nullable, toujours null pour l'instant. Sera extrait du JWT dans une phase ultérieure. |
| **Suppression physique** | L'endpoint DELETE supprime physiquement l'enregistrement. En production, préférer une suppression logique (champ `cancelled`). |
| **Utilisateur MySQL** | `root` sans mot de passe utilisé localement. Créer un utilisateur dédié (`payment_svc`) pour les autres environnements. |

---

## Scénario de test complet (curl PowerShell)

```powershell
# a) Créer un remboursement
curl.exe -s -X POST http://localhost:8085/api/refunds `
  -H "Content-Type: application/json" `
  -d "{\"paymentId\":1,\"amount\":25.50,\"reason\":\"Trajet annulé\"}"

# b) Lister tous les remboursements
curl.exe -s http://localhost:8085/api/refunds

# c) Obtenir par id
curl.exe -s http://localhost:8085/api/refunds/1

# d) Mettre à jour
curl.exe -s -X PUT http://localhost:8085/api/refunds/1 `
  -H "Content-Type: application/json" `
  -d "{\"paymentId\":1,\"amount\":20.00,\"reason\":\"Montant corrigé\"}"

# e) Doublon -> 409
curl.exe -s -X POST http://localhost:8085/api/refunds `
  -H "Content-Type: application/json" `
  -d "{\"paymentId\":1,\"amount\":25.50,\"reason\":\"Doublon\"}"

# f) Montant négatif -> 400
curl.exe -s -X POST http://localhost:8085/api/refunds `
  -H "Content-Type: application/json" `
  -d "{\"paymentId\":2,\"amount\":-5}"

# g) ID non numérique -> 400
curl.exe -s http://localhost:8085/api/refunds/abc

# h) ID inexistant -> 404
curl.exe -s http://localhost:8085/api/refunds/9999

# i) Supprimer
curl.exe -s -X DELETE http://localhost:8085/api/refunds/1

# j) Vérifier la suppression -> 404
curl.exe -s http://localhost:8085/api/refunds/1
```
