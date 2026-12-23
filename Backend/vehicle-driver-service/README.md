# Vehicle & Driver Service

> **Version finale.** Ce service tourne avec Docker Compose et s'utilise par la Gateway (http://localhost:8089). Lancement : [README principal](../../README.md). Endpoints et événements : [scénarios](../../docs/SCENARIOS_STATUS.md). Le texte ci-dessous décrit l'étape précédente du projet.

Le service persiste trois tables relationnelles, décrites par les entités JPA et générées/mises à jour par Hibernate (`spring.jpa.hibernate.ddl-auto=update`) :

- `vehicles` : véhicule et conducteur propriétaire ; la plaque est unique.
- `driver_documents` : type de document, nom du fichier et date de dépôt, avec une clé étrangère vers `vehicles`. Le fichier lui-même reste dans le stockage du service ; seule son information de référence est persistée.
- `verification_requests` : demande liée au véhicule, statut (`PENDING`, `VERIFIED`, `REJECTED`), commentaire administrateur, décideur et dates de demande/décision.

Les repositories JPA permettent de lister les documents et les demandes par véhicule ainsi que les demandes par statut. Les routes métier d'upload, de décision administrative et les contrôles d'autorisation ne sont pas encore implémentés.

## Démarrer en local

Depuis ce dossier, avec Java 17 et Maven :

```bash
mvn org.springframework.boot:spring-boot-maven-plugin:4.0.10:run
```

La configuration principale utilise MySQL (`vehicle_db`, port `3306`). Hibernate crée ou complète les trois tables au démarrage. Configurez `spring.datasource.url`, `spring.datasource.username` et `spring.datasource.password` dans `application.properties` selon votre installation.

## Endpoints

| Méthode | URL | Résultat |
| --- | --- | --- |
| POST | `/api/vehicles` | Créer, HTTP 201 |
| GET | `/api/vehicles` | Lister, HTTP 200 |
| GET | `/api/vehicles/{id}` | Lire un véhicule, HTTP 200 ou 404 |
| PUT | `/api/vehicles/{id}` | Remplacer les champs, HTTP 200 ou 404 |
| DELETE | `/api/vehicles/{id}` | Supprimer, HTTP 204 ou 404 |

Exemple de corps JSON pour POST :

```json
{
  "driverId": 1,
  "brand": "Toyota",
  "model": "Yaris",
  "plate": "123 TUN 4567",
  "seats": 5,
  "color": "Blanche"
}
```

Le statut initial est `PENDING`. Un doublon de plaque renvoie HTTP 409 et une requête invalide renvoie HTTP 400.

## Essais Postman

Importer `postman/Vehicle-CRUD.postman_collection.json` dans Postman, démarrer le service puis exécuter les six requêtes dans l'ordre. La collection vérifie la création, la liste, la lecture, la modification, la suppression et le HTTP 404 attendu après suppression. Elle enregistre automatiquement l'identifiant créé dans la variable `vehicleId`.
