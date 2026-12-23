package tn.campusride.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur de vérification pour l'atelier Eureka.
 *
 * TEMPORAIRE atelier : À SUPPRIMER avant l'intégration.
 * Cet endpoint n'est PAS sécurisé et ne fait PAS partie du contrat d'API
 * du payment-service. Il sert uniquement à confirmer que le service démarre
 * correctement et est joignable via son port ou via la Gateway.
 */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments Health", description = "Vérification de disponibilité du microservice payment-service")
public class HelloController {

    // TEMPORAIRE atelier : À SUPPRIMER avant l'intégration
    @Operation(
            summary = "Vérifier l'état du service Payment",
            description = "Retourne un message confirmant que payment-service est démarré et joignable via Eureka/Gateway."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Service disponible")
    })
    @GetMapping("/hello")
    public String hello() {
        return "payment-service is UP and registered in Eureka!";
    }
}

