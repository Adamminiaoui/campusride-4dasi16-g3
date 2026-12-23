package tn.campusride.vehicle.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Statut de vérification global d'un conducteur")
public record DriverStatusResponse(
        Long userId,
        @Schema(allowableValues = {"VERIFIED", "PENDING", "REJECTED", "NONE"}) String verificationStatus,
        int vehicleCount) {
}