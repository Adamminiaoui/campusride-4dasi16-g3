# Architecture et séquences finales

Version livrée. Les images PNG de ce dossier décrivent la conception de la validation 1 ; GitHub affiche directement les schémas ci-dessous.

## Architecture

```mermaid
flowchart TB
  N[Navigateur, Postman] -->|8089| G[Gateway]
  G --> F[Site nginx]
  G -->|random| U[User 8081]
  G -->|round robin| V[Vehicle & Driver 8082]
  G -->|round robin| R[Ride 8083]
  G -->|random| B[Booking 8094 et 8096]
  G -->|random| P[Payment 8085]
  G -->|round robin| W[Review 8086 et 8087]
  G -->|random| C[Recommendation 8088 Python]
  U --- UD[(MySQL user_db)]
  V --- VD[(MySQL vehicle_db)]
  R --- RD[(MySQL ride_db)]
  B --- BD[(MySQL booking_db)]
  P --- PD[(MySQL payment_db)]
  W --- WD[(MySQL review_db)]
  C --- CD[(MongoDB)]
  U --> K[Keycloak 8180]
  K --- KD[(MySQL keycloak)]
  U & V & R & B & P & W & C <-->|événements| Q{{RabbitMQ campusride.events}}
  E[Eureka 8761] <--> E2[Eureka 8762]
```

Chaque service et la Gateway s'enregistrent dans les deux Eureka. Les services s'appellent entre eux en HTTP par leur nom Eureka (`/internal/**`, avec la clé interne et le jeton). Tous les conteneurs sont sur le réseau `campusride` et chacun a son volume.

## Ordre de démarrage

```mermaid
flowchart LR
  A[Bases, RabbitMQ, Eureka] --> K[Keycloak] --> S[Microservices]
  K --> G[Gateway]
  F[Site] --> G
  S --> D[Données de démonstration]
  G --> D
```

## Connexion

```mermaid
sequenceDiagram
  participant N as Site
  participant G as Gateway
  participant U as User
  participant K as Keycloak
  participant B as Booking
  N->>G: POST /api/auth/login
  G->>U: même requête
  U->>K: email et mot de passe
  K-->>U: jeton RS256 (iss, uid, rôles)
  U-->>N: jeton
  N->>G: GET /api/bookings/mine + jeton
  G->>G: signature, expiration, iss
  G->>B: requête + jeton
  B->>B: nouvelle vérification, rôle Spring
  B-->>N: réservations
```

## Réserver et payer (B-B1)

```mermaid
sequenceDiagram
  participant N as Passager
  participant B as Booking
  participant R as Ride
  participant P as Payment
  participant U as User
  participant Q as RabbitMQ
  N->>B: POST /api/bookings
  B->>R: prendre les places
  B->>P: payer
  P->>U: compte actif ?
  alt carte acceptée
    P-->>B: payé
    B-->>N: 201 réservation confirmée
    B->>Q: booking.confirmed.v1
    P->>Q: payment.completed.v1
  else carte refusée
    P-->>B: 402
    B->>R: rendre les places
    B-->>N: 402
  end
```

## Annuler un trajet (événements)

```mermaid
sequenceDiagram
  participant D as Conducteur
  participant R as Ride
  participant Q as RabbitMQ
  participant B as Booking
  participant P as Payment
  D->>R: PUT /api/rides/{id}/cancel
  R->>Q: ride.cancelled.v1
  Q->>B: réservations annulées
  B->>Q: booking.cancelled.v1
  Q->>P: remboursement, une seule fois
  P->>Q: payment.refunded.v1
  Q->>B: réservation marquée remboursée
```

## Fin de trajet, avis et modération

```mermaid
sequenceDiagram
  participant D as Conducteur
  participant B as Booking
  participant R as Ride
  participant Q as RabbitMQ
  participant W as Review
  participant U as User
  participant C as Recommendation
  D->>B: complete-ride
  B->>R: trajet terminé
  B->>Q: booking.completed.v1
  Q->>W: invitations à noter, 7 jours
  W->>Q: review.invitation.created.v1
  Q->>U: affichées dans le tableau de bord
  Note over W: un passager note le conducteur
  W->>Q: review.reputation.updated.v1
  Q->>U: niveau de confiance
  Q->>C: classement des conducteurs
  Note over W,U: 3 signalements acceptés, compte désactivé
  U->>Q: user.disabled.v1
```

## Qui écoute quoi

| Événement | Consommateurs |
| --- | --- |
| `user.registered.v1` | Recommendation |
| `user.disabled.v1`, `user.reactivated.v1` | Vehicle & Driver, Review ; Ride et Booking pour `disabled` |
| `vehicle.verified.v1`, `vehicle.rejected.v1` | Recommendation |
| `vehicle.maintenance.due.v1` | Aucun pour l'instant |
| `ride.published.v1` | Recommendation |
| `ride.cancelled.v1` | Booking, Recommendation |
| `ride.completed.v1` | Vehicle & Driver, Recommendation |
| `ride.departing.soon.v1` | Booking |
| `booking.confirmed.v1` | Recommendation |
| `booking.cancelled.v1` | Payment, Ride, Recommendation |
| `booking.completed.v1` | Payment, Review, Recommendation |
| `payment.completed.v1`, `payment.refunded.v1` | Booking |
| `review.reputation.updated.v1` | User, Vehicle & Driver, Recommendation |
| `review.invitation.created.v1` | User |
| `review.profile.updated.v1` | Recommendation |
