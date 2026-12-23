package tn.campusride.payment.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration OpenAPI / Swagger pour payment-service.
 *
 * Le serveur relatif "/" permet à Swagger UI (y compris via le portail unifié
 * de l'API Gateway sur http://localhost:8085/swagger-ui.html) d'envoyer
 * les requêtes directement vers l'hôte courant sans problème CORS.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "CampusRide — Payment Service API",
                version = "1.0.0",
                description = "API de gestion des paiements et remboursements du projet CampusRide.",
                contact = @Contact(name = "Équipe CampusRide — Aziz Soltani")
        ),
        servers = {
                @Server(url = "/", description = "Serveur courant (Gateway ou accès direct)")
        }
)
public class OpenApiConfig {
}
