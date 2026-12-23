# User Service

**Responsable : Yesmine Chourou.** Port interne 8081, nom Eureka `user-service`, base MySQL `user_db`.

Comptes, rôles, universités, profils de confiance et tableau de bord. Les mots de passe et les jetons sont gérés par Keycloak ; ce service garde le profil et reporte dans Keycloak les rôles et les désactivations.

Lancement : [README principal](../../README.md). Endpoints et événements : [scénarios U](../../docs/SCENARIOS_STATUS.md).

Tests : `mvn -f Backend/user-service/pom.xml test`
