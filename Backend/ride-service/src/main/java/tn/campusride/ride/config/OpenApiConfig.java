package tn.campusride.ride.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre lisible dans le Swagger unifie de la Gateway, et bouton "Authorize" pour coller un JWT. */
@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI rideOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Ride Service").version("0.1.0")
                        .description("Trajets CampusRide : publication, recherche, places et statut (Membre 3)."))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
