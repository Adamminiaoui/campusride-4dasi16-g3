package tn.campusride.vehicle.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Décision de l'administrateur sur une demande de vérification")
public record VerificationDecisionRequest(
        @Schema(description = "Nouveau statut", allowableValues = {"VERIFIED", "REJECTED"}, example = "VERIFIED")
        @NotBlank(message = "Le statut est obligatoire")
        String status,

        @Schema(description = "Commentaire de l'administrateur", example = "Documents conformes")
        @Size(max = 1000, message = "Le commentaire ne doit pas dépasser 1000 caractères")
        String adminComment) {
}