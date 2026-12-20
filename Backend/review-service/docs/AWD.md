# CampusRide — Compte rendu individuel AWD

**Amine Bel Haj** · Review Service · Branche `feature/review-service`

**Validation de référence du 19 décembre 2026** · Java 17 · Spring Boot 3.5.16 · Spring Cloud 2025.0.3

## 1. Résultat et périmètre

Review contrôle qui peut publier un avis, donne à la modération des informations utiles pour décider et diffuse les changements qui intéressent les autres services. Les sept traitements sont développés dans Review. Les tests automatisés valident leurs règles et les échanges avec des doubles de test. Les essais de messagerie ont utilisé un broker réel. L’intégration avec l’ensemble des services du groupe reste à démontrer.

| Exigence | Réalisation | Preuve locale | Limite de validation |
|---|---|---|---|
| Deux fonctionnalités synchrones avec un partenaire | [A1](A1.md) et [A2](A2.md) | 15 + 17 tests dédiés | Booking et User simulés en HTTP |
| Deux fonctionnalités synchrones avec au moins deux partenaires | [B1](B1.md) et [B2](B2.md) | 19 + 22 tests dédiés | Deux lectures Booking de production manquent |
| Trois fonctionnalités asynchrones | [C1](C1.md), [C2](C2.md) et [C3](C3.md) | 16 + 7 + 9 tests dédiés | Producteurs et consommateurs partenaires à raccorder |

Les 105 tests dédiés et les 49 tests transversaux donnent **154 réussites**. Les quatre scénarios synchrones sont distincts. A2 consulte deux personnes auprès d’un seul service. B2 interroge jusqu’à trois partenaires et s’arrête dès qu’un refus ou une indisponibilité rend le score inutile ou impossible.

## 2. Architecture et responsabilités

### Requêtes synchrones

```mermaid
flowchart LR
  Client[Interface ou Postman] -->|HTTP| Gateway[Gateway 8089]
  Client -->|Validation directe| Review[Review 8086]
  Gateway -->|Routes publiques configurées| Review
  Review -->|Transactions locales| DB[(MariaDB)]
  Review -->|A1, B1, B2| Booking[Booking]
  Review -->|A2, B2| User[User]
  Review -->|B1| Ride[Ride]
  Review -->|B2| Vehicle[Vehicle et Driver]
  Review -.->|Découverte selon le client| Eureka[Eureka]
```

Review est responsable de ses avis, signalements, réputations, invitations et projections. Il ne lit aucune base partenaire. Les clients utilisent des délais de connexion de 2 secondes et de lecture de 3 secondes. Les URL des partenaires ciblent directement les services. La validation de référence a utilisé des serveurs HTTP de test, des mocks et des identités de test. La flèche Gateway décrit le déploiement prévu pour les routes configurées.

### Événements asynchrones

```mermaid
flowchart TD
  Booking[Booking ou producteur de test] -->|booking.completed.v1| Topic[campusride.events]
  User[User ou producteur de test] -->|user.disabled.v1 et user.reactivated.v1| Topic
  Topic --> C1[Invitations]
  Topic --> C3[Comptes]
  HTTP[Création, édition, suppression et modération] --> C2[Réputation]
  C1 --> TX[Transaction locale avec outbox]
  C2 --> TX
  C3 --> TX
  TX --> Dispatcher[Publication avec confirmation]
  Dispatcher --> Broker[campusride.events]
  Broker --> Consumers[Files des abonnés]
  C1 -.->|Échec répété| DLQ1[DLQ Booking]
  C3 -.->|Échec répété| DLQ3[DLQ User]
```

L’état métier et le message sortant sont écrits ensemble. Un traitement planifié lit les lignes en attente, publie des messages persistants, attend la confirmation du broker et vérifie les retours pour absence de routage. Après échec, le délai augmente de 2 secondes jusqu’à 5 minutes. Une panne entre confirmation et validation SQL peut produire une rediffusion. La livraison est **au moins une fois**. L’abonné doit dédupliquer les identifiants et comparer les versions lorsqu’elles existent. Les consommateurs C1 et C3 effectuent trois tentatives au total avant transfert vers leur DLQ.

## 3. Scénarios métier

### A1 — Éligibilité avant création

Le POST déduit l’auteur du JWT, valide la note, interdit l’autoévaluation et vérifie l’unicité du triplet trajet, auteur et destinataire. Booking décide de l’éligibilité d’une paire conducteur-passager pour un trajet terminé. Review vérifie la cohérence de la réponse standard. Une création autorisée produit 201, un refus 403, un doublon 409 et une réponse partenaire indisponible ou incohérente 503. L’échec ne crée aucun avis. Avec C3, le compte est contrôlé avant Booking puis sous verrou après la réponse.

### A2 — Dossier de signalement

Un ADMIN ouvre un dossier, consulte l’avis et le motif, puis voit les profils de l’auteur et du déclarant ainsi que l’historique antérieur. Un compte absent est marqué `found=false`. Une indisponibilité User donne 503. Une menace ou deux signalements antérieurs acceptés donnent HIGH. Un motif modéré et un antécédent donnent aussi HIGH. Un seul de ces deux facteurs donne MEDIUM. Sinon la priorité est LOW. Cette indication ne déclenche aucune sanction automatique.

### B1 — Bilan d’un trajet

Review vérifie le trajet avec Ride puis établit les paires d’évaluation à partir des réservations terminées. Chaque passager distinct peut évaluer le conducteur et réciproquement. Un avis masqué occupe sa paire unique mais ne contribue pas à la moyenne. Avec trois passagers et deux avis visibles de 4 et 5, le scénario donne six évaluations possibles, deux reçues, quatre manquantes, 33,33 % de réalisation et une moyenne de 4,50. Avec zéro paire, le taux reste nul au sens JSON. Si la liste manque, le résultat est `PARTICIPANT_LIST_UNAVAILABLE` avec `statistics=null`.

### B2 — Fiabilité du conducteur

Le calcul exige un compte ACTIVE avec rôle DRIVER et un dossier VERIFIED. Le score utilise 18 fois la moyenne sur 5, plus 10 fois la proportion de réservations terminées parmi les terminées et annulées, moins 10 points par avis distinct avec signalement accepté, dans la limite de trois avis. Le résultat est arrondi à l’entier et borné entre 0 et 100. La réputation domine car Booking ne précise pas qui a annulé. À partir de 70, le statut est FIABLE. En dessous, il est A_SURVEILLER. Une inéligibilité vérifiée donne NON_ELIGIBLE. Un historique insuffisant ou une source manquante donne INCOMPLET. Ces deux derniers états conservent `score=null`.

### C1 — Invitations après réservation

Le consommateur vérifie le message et l’éligibilité A1. Une réservation admissible crée les deux directions, sauf paire déjà couverte. L’échéance se situe sept jours après la fin de réservation. Une invitation en attente produit `review.invitation.created.v1`. La publication de l’avis clôture l’invitation correspondante. Les reçus, les contraintes uniques et la réconciliation protègent les rejeux et les créations concurrentes. Un compte désactivé empêche la création des deux invitations.

### C2 — Synchronisation de la réputation

Création, modification, suppression, masquage et restauration recalculent la moyenne visible et le nombre d’avis. Un verrou par utilisateur sérialise les mises à jour. Seul un changement réel produit `review.reputation.updated.v1`. Le message comprend identifiant, valeurs avant et après, motif, horodatage et version. Le test rejoue les versions 2, 2, 1 et 1, 2, 2 dans deux consommateurs distincts. Les deux conservent la version 2. La reprise après indisponibilité et le rollback après confirmation sont couverts.

### C3 — Désactivation et réactivation

Le dernier état versionné est conservé localement. La désactivation annule uniquement les invitations PENDING des deux directions, bloque la création malgré un JWT encore valide et conserve avis, signalements et réputation. La sortie `review.profile.updated.v1` indique le statut, la version et le nombre d’annulations. Une réactivation plus récente autorise les opérations futures sans rouvrir les invitations annulées. Les comptes inconnus suivent A1. Une synchronisation initiale des comptes déjà désactivés est donc nécessaire. Le délai de livraison crée une fenêtre pendant laquelle Review peut encore accepter une publication.

## 4. Preuves de validation

### Construction et régressions

La commande `mvn -o verify` exécutée dans le module avec Maven 3.9.16 a produit le JAR Spring Boot et le résultat suivant en 50,050 secondes.

```text
Tests run: 154, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Périmètre | Classes de référence | Réussites |
|---|---|---:|
| A1 | BookingEligibilityIntegrationTest, RestBookingClientTest | 15 |
| A2 | ReportDetailIntegrationTest, ReportPriorityTest | 17 |
| B1 | RideSummaryIntegrationTest, RideReviewSummaryServiceTest | 19 |
| B2 | DriverReliabilityIntegrationTest, DriverReliabilityServiceTest | 22 |
| C1 | BookingCompletedTest, InvitationIntegrationTest, RabbitInvitationIntegrationTest | 16 |
| C2 | ReputationOutboxIntegrationTest, RabbitReputationIntegrationTest | 7 |
| C3 | AccountEventTest, RabbitAccountIntegrationTest | 9 |
| Transversal | ReviewApplicationTest, sécurité, démo, Swagger et services métier | 49 |

Les trois classes Rabbit ont chacune exécuté un test contre RabbitMQ 4.4.2. C1 et C2 utilisent H2. C3 utilise une MariaDB 11.4 jetable, un JWT signé par une clé de test et un client Booking simulé. Le scénario C3 a observé 201, puis 403 pendant une désactivation concurrente, 403 avant tout nouvel appel Booking et 201 après réactivation. Les preuves locales sont dans `target/awd-final.log` et les rapports Surefire, exclus de Git.

### Base de données et démarrage

La sauvegarde de la base locale a été restaurée dans une instance distincte de MariaDB 10.4.32. V001, V002 puis V003 ont été validées sur la copie, **puis appliquées à la base réelle locale `review_db` sur 3306**. Le schéma final contenait 11 tables, dont 8 nouvelles. La contrainte de statut permet CANCELLED. Les valeurs de `CHECKSUM TABLE` ont été comparées avant et après la migration.

| Table historique | Avant | Après |
|---|---:|---:|
| reviews | 2678175204 | 2678175204 |
| reports | 0 | 0 |
| reputations | 2419438304 | 2419438304 |

Le JAR a démarré sous Windows sur 8086 en 34,349 secondes avec les profils c1, c2 et c3, Hibernate en validation et un broker de test. L’écoute HTTP était limitée à la boucle locale et l’inscription de cette instance temporaire dans Eureka était désactivée. Les deux files entrantes avaient chacune un consommateur. Les GET de la page, des avis de l’utilisateur 1 et de sa réputation ont renvoyé 200. Sans jeton, le POST d’avis et les trois lectures administratives A2, B1 et B2 ont renvoyé 401. Le profil initial default a ensuite été restauré et la page a répondu 200. Les ressources temporaires ont été arrêtées. La connexion au registre du groupe a expiré. La validation via Gateway et Keycloak du groupe reste ouverte.

## 5. Démonstration et contrats à obtenir

Utiliser une base jetable et les instructions du [README](../README.md). Les cinq collections réunissent 45 requêtes. Leur structure, les variables, les méthodes, les chemins et la syntaxe des scripts ont été contrôlés hors ligne. Les requêtes HTTP n’ont pas été exécutées depuis Postman pendant cette revue finale.

| Étape | Action à présenter | Résultat à montrer |
|---|---|---|
| [A1](A1.postman_collection.json) · 9 requêtes | Activer `allowA1Writes=yes` uniquement sur une instance jetable. Créer puis rejouer la même paire. | 201 puis 409, refus des paires interdites et 503 en cas de panne simulée |
| [A2](A2.postman_collection.json) · 9 | Comparer un utilisateur standard et un ADMIN, puis trois historiques préparés. | 403 puis détail, LOW, MEDIUM, HIGH |
| [B1](B1.postman_collection.json) · 10 | Comparer trajet terminé, trajet ouvert, absence de passagers et liste indisponible. | Statistiques complètes uniquement si calculables |
| [B2](B2.postman_collection.json) · 12 | Comparer conducteur vérifié, compte désactivé, profil sans historique et source indisponible. | Statut justifié et absence de score fictif |
| [C1 à C3](C1-C3.postman_collection.json) · 5 | Lire les avis et la réputation avant et après une mutation isolée. Après chaque événement de compte, attendre sa consommation avant le POST. Activer `allowIsolatedWrites=yes` uniquement sur une base jetable. | Les lectures HTTP complètent les reçus SQL, les outbox et les files réelles. Un 403 seul ne prouve pas la cause du refus. |

Pour les événements, utiliser les scénarios [C1](C1.md), [C2](C2.md) et [C3](C3.md). La collection HTTP ne publie aucun message AMQP. Les producteurs et consommateurs de démonstration sont confinés aux tests.

| Responsable | Contrat constaté dans la branche étudiée | Travail restant |
|---|---|---|
| Booking · `e934370` | `GET /internal/bookings/eligibility` sous profil crud | Confirmer la version déployée et la clé interne. Fournir une liste exhaustive par trajet pour B1 et un agrégat par conducteur pour B2. La lecture globale `GET /dev/bookings` est désactivée par défaut. Publier BookingCompleted après validation de la réservation. |
| User · `9f40b75` | `GET /internal/users/{id}`, statuts et rôles | Sécuriser le réseau interne, confirmer les identifiants et produire les transitions de compte avec version monotone, rejeu et état initial. |
| Ride · `bc1275b` | `GET /internal/rides/{id}` | Confirmer le profil crud, la clé et la disponibilité du statut COMPLETED. |
| Vehicle & Driver · `9f296c8` | `GET /internal/drivers/{userId}/status` | Confirmer que VERIFIED, dérivé des véhicules, répond à la règle de validation du dossier conducteur. |
| Abonnés RabbitMQ | Les clés de sortie C1, C2 et C3 sont proposées. | Valider les schémas, droits de publication, files durables, déduplication et traitement des versions. |
| Infrastructure · Gateway `511288f` | Les chemins administratifs B1, B2 et restauration C2 nécessitent une vérification de routage. | Rétablir l’accès Eureka, confirmer les routes publiques, le transfert du JWT, l’issuer, l’audience, les rôles et le claim numérique. Garder les chemins internes privés. |

**Conclusion.** Les sept traitements et les tests locaux répondent à la répartition AWD demandée. Une validation interservices complète suppose encore des contrats Booking et User, des abonnés opérationnels et une démonstration sur le réseau du groupe.
