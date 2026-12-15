package tn.campusride.vehicle.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tn.campusride.vehicle.dto.VerificationDecisionRequest;
import tn.campusride.vehicle.dto.VerificationDecisionResponse;
import tn.campusride.vehicle.service.VerificationDecisionService;

@RestController
@RequestMapping("/api/admin/verifications")
@Tag(name = "admin-verification-controller", description = "Validation des demandes de vérification de véhicule")
public class AdminVerificationController {
    private final VerificationDecisionService decisionService;

    public AdminVerificationController(VerificationDecisionService decisionService) {
        this.decisionService = decisionService;
    }

    @PutMapping("/{id}")
    @Operation(summary = "Valider ou refuser une demande de vérification",
            description = "VERIFIED attribue le rôle DRIVER via le User Service. REJECTED n'attribue aucun rôle.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demande mise à jour"),
            @ApiResponse(responseCode = "400", description = "Statut invalide", content = @Content),
            @ApiResponse(responseCode = "404", description = "Demande ou utilisateur introuvable", content = @Content),
            @ApiResponse(responseCode = "503", description = "User Service indisponible", content = @Content)
    })
    public VerificationDecisionResponse decide(@PathVariable("id") Long id,
                                               @Valid @RequestBody VerificationDecisionRequest body) {
        return decisionService.decide(id, body.status(), body.adminComment());
    }
}