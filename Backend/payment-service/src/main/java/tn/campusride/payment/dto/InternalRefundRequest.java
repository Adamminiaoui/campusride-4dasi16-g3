package tn.campusride.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * DTO d'entrée pour le remboursement idempotent d'une réservation (P-S1).
 */
@Schema(description = "Requête de remboursement interne par bookingId")
public record InternalRefundRequest(

        @Schema(description = "Identifiant de la réservation à rembourser", example = "101")
        @NotNull(message = "Le champ bookingId est obligatoire")
        @Positive(message = "Le champ bookingId doit être un entier positif")
        Long bookingId,

        @Schema(description = "Motif du remboursement", example = "Trajet annulé")
        @Size(max = 255, message = "Le motif ne peut pas dépasser 255 caractères")
        String reason
) {
}
