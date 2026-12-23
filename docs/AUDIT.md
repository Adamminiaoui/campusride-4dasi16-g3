# État initial

Constats faits avant l'intégration, et ce qu'ils sont devenus.

| Constat | Suite donnée |
| --- | --- |
| Services dans des branches séparées, jamais réunis | Réunis dans `main`, branches d'origine intactes |
| Adresses IP des PC écrites en dur | Remplacées par les noms Eureka et des variables d'environnement |
| Notification prévu mais vide | Remplacé par Recommendation |
| Ports en conflit entre Review 2 et Recommendation | Recommendation passe sur 8088 |
| Pas d'asynchrone, sauf dans Review | RabbitMQ dans les sept services |
| Jetons HS256 à secret partagé | Keycloak |
| Payment rappelait Booking pendant une réservation | Appel circulaire supprimé |
| Une page de test par service | Un seul site |
| Aucun Dockerfile | Un par service, un compose |
