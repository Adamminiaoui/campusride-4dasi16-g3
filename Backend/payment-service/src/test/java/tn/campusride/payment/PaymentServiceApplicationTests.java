package tn.campusride.payment;

import org.junit.jupiter.api.Test;

/**
 * Test de démarrage du contexte Spring.
 *
 * @SpringBootTest intentionnellement RETIRÉ : ce test démarrerait le contexte
 * Spring complet et tenterait une connexion MySQL, ce qui ferait échouer
 * mvn test sans XAMPP démarré. Ce test doit être remis en place uniquement
 * dans un environnement avec base de données disponible (CI/CD, intégration).
 *
 * Les tests unitaires (RefundServiceTest, RefundControllerTest,
 * RefundRequestValidationTest) ne dépendent pas de XAMPP et passent toujours.
 */
class PaymentServiceApplicationTests {

    @Test
    void contextLoads() {
        // Test de démarrage du contexte Spring désactivé sans XAMPP.
        // À réactiver avec @SpringBootTest et une base de test (H2 ou XAMPP) en CI.
    }
}

