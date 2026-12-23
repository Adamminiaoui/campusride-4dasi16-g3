# Les 46 scénarios

Chaque membre : 2 synchrones avec un service (S), 2 synchrones avec au moins deux services (B), 3 asynchrones (A). Le service partagé en a 4 (G). Le synchrone passe en HTTP par Eureka, l'asynchrone par RabbitMQ.

**État : 46 sur 46 écrits.** La colonne « Preuve » dit comment chacun a été vérifié : *Docker* par `tests/scenarios.py` sur la plateforme complète, *unitaire* par les tests du service.

## User (Yesmine Chourou)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| U-S1 | `GET /api/users/{id}/trust-profile` : niveau de confiance | Review | Docker |
| U-S2 | `GET /api/admin/users/{id}/driver-file` : fiche conducteur | Vehicle & Driver | Docker |
| U-B1 | `DELETE /api/users/me` : refus s'il reste une réservation ou un trajet | Booking, Ride | Unitaire |
| U-B2 | `GET /api/users/me/dashboard` : tableau de bord | Booking, Payment, Review | Docker |
| U-A1 | Inscription | publie `user.registered.v1` | Docker et unitaire |
| U-A2 | Compte désactivé ou réactivé | publie `user.disabled.v1`, `user.reactivated.v1` | Docker |
| U-A3 | Réputation et invitations à noter | consomme `review.reputation.updated.v1`, `review.invitation.created.v1` | Docker |

## Vehicle & Driver (Ines Mzoughi)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| V-S1 | `POST /api/vehicles` : compte actif, nombre de véhicules limité | User | Docker |
| V-S2 | `DELETE /api/vehicles/{id}` : refus si un trajet actif l'utilise | Ride | Unitaire |
| V-B1 | `GET /api/admin/verifications/{id}/file` : dossier et risque | User, Review | Docker |
| V-B2 | `GET /api/vehicles/me/overview` : trajets et réputation | Ride, Review | Unitaire |
| V-A1 | Décision de l'administrateur | publie `vehicle.verified.v1`, `vehicle.rejected.v1` | Docker |
| V-A2 | Véhicules suspendus avec le compte | consomme `user.disabled.v1`, `user.reactivated.v1` | Docker |
| V-A3 | Compteur de trajets, entretien à prévoir | consomme `ride.completed.v1`, publie `vehicle.maintenance.due.v1` | Docker (compteur) |

## Ride (Ahmed Aatrous)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| R-S1 | `POST /api/rides` : véhicule vérifié, pas de chevauchement | Vehicle & Driver | Docker |
| R-S2 | `GET /api/rides` : recherche, note minimum, tri | Review | Docker |
| R-B1 | `GET /api/rides/{id}/full` : fiche complète | User, Review, Vehicle & Driver | Docker |
| R-B2 | `PUT /api/rides/{id}` : modification contrôlée | Booking, Vehicle & Driver | Docker |
| R-A1 | Cycle de vie du trajet | publie `ride.published.v1`, `ride.cancelled.v1`, `ride.completed.v1` | Docker |
| R-A2 | Compte désactivé : trajets annulés | consomme `user.disabled.v1` | Docker |
| R-A3 | Départ dans moins de deux heures | tâche planifiée, publie `ride.departing.soon.v1` | Docker |

## Booking (Adam Miniaoui)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| B-S1 | `GET /api/bookings/ride/{rideId}` : passagers du trajet | User | Docker |
| B-S2 | `POST /api/bookings/ride/{rideId}/complete-ride` : clôture | Ride | Docker |
| B-B1 | `POST /api/bookings` : réserver et payer, places rendues si refus | Ride, Payment | Docker |
| B-B2 | `DELETE /api/bookings/{id}` : annuler et rembourser | Ride, Payment | Docker |
| B-A1 | Trajet annulé : réservations annulées | consomme `ride.cancelled.v1` | Docker |
| B-A2 | Compte désactivé : réservations à venir annulées | consomme `user.disabled.v1` | Docker |
| B-A3 | Vie de la réservation | publie `booking.confirmed.v1`, `booking.cancelled.v1`, `booking.completed.v1` | Docker |

## Payment (Aziz Soltani)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| P-S1 | `POST /internal/payments` : compte actif avant d'encaisser | User | Docker |
| P-S2 | `POST /api/admin/payments/{id}/refund` | Booking | Docker |
| P-B1 | `GET /api/payments/driver/earnings` | Ride, Booking | Docker |
| P-B2 | `GET /api/admin/payments/report` | User, Booking, Ride | Docker |
| P-A1 | Réservation annulée : un seul remboursement | consomme `booking.cancelled.v1` | Docker |
| P-A2 | Réservation terminée : gain du conducteur | consomme `booking.completed.v1` | Docker |
| P-A3 | Paiement et remboursement | publie `payment.completed.v1`, `payment.refunded.v1` | Docker |

## Review (Amine Bel Haj)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| A1 | `POST /api/reviews` : seulement après un trajet commun terminé | Booking | Docker |
| A2 | `GET /api/admin/reports/{id}` : dossier de modération | User | Docker |
| B1 | `GET /api/admin/reviews/rides/{rideId}/summary` | Ride, Booking | Docker |
| B2 | `GET /api/admin/drivers/{driverId}/reliability` | User, Vehicle & Driver, Booking | Docker |
| C1 | Invitations à noter, valables sept jours | consomme `booking.completed.v1`, publie `review.invitation.created.v1` | Docker |
| C2 | Réputation recalculée | publie `review.reputation.updated.v1` | Docker |
| C3 | Compte désactivé : invitations annulées | consomme `user.disabled.v1`, publie `review.profile.updated.v1` | Unitaire |

## Recommendation (toute l'équipe, Python et MongoDB)
| Id | Fonction | Partenaires ou événements | Preuve |
| --- | --- | --- | --- |
| G1 | `GET /api/recommendations` : trajets classés | Ride, Booking, Review | Docker |
| G2 | `GET /api/recommendations/drivers` : conducteurs fiables | User, Vehicle & Driver, Review | Docker |
| G3 | `GET /api/recommendations/popular-routes` : liaisons populaires | consomme les événements Ride et Booking | Docker |
| G4 | Classement mis à jour avec la réputation | consomme `review.reputation.updated.v1`, `vehicle.verified.v1` | Docker |
