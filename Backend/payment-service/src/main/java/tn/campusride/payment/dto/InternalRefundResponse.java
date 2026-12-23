package tn.campusride.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO de réponse pour le remboursement idempotent d'une réservation (P-S1).
 */
@Schema(description = "Réponse d'un remboursement interne idempotent")
public record InternalRefundResponse(

        @Schema(description = "Identifiant du remboursement", example = "1")
        Long id,

        @Schema(description = "Identifiant du paiement remboursé", example = "1")
        Long paymentId,

        @Schema(description = "Identifiant de la réservation", example = "101")
        Long bookingId,

        @Schema(description = "Montant remboursé", example = "15.00")
        BigDecimal amount,

        @Schema(description = "Motif du remboursement", example = "Trajet annulé")
        String reason,

        @Schema(description = "Statut du paiement après remboursement", example = "REFUNDED")
        String status,

        @Schema(description = "Indique si le remboursement avait déjà été effectué (idempotence)", example = "false")
        boolean alreadyRefunded,

        @Schema(description = "Date du remboursement")
        LocalDateTime refundedAt
) {
}
