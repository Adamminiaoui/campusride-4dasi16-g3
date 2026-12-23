package tn.campusride.payment.client;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * Réponse minimale attendue de {@code booking-service} sur {@code GET /internal/bookings/{id}}.
 *
 * <p>Ce DTO représente l'état d'une réservation tel que renvoyé par booking-service.
 * Il permet à payment-service de valider les conditions métier avant de créer un paiement
 * ou d'effectuer un remboursement.</p>
 *
 * @param bookingId   Identifiant unique de la réservation
 * @param userId      Identifiant de l'utilisateur ayant effectué la réservation
 * @param rideId      Identifiant du trajet associé à la réservation
 * @param amount      Montant de la réservation (doit correspondre au montant du paiement)
 * @param status      Statut de la réservation (ex: CONFIRMED, CANCELLED, COMPLETED)
 * @param refundable  Indique si la réservation peut être remboursée
 * @param cancelled   Indique si la réservation a été annulée
 * @param paid        Indique si la réservation a déjà été payée
 */
@Schema(description = "Réponse du booking-service pour une réservation")
public record BookingClientResponse(
        @Schema(description = "Identifiant de la réservation", example = "101")
        Long bookingId,

        @Schema(description = "Identifiant de l'utilisateur", example = "2")
        Long userId,

        @Schema(description = "Identifiant du trajet", example = "55")
        Long rideId,

        @Schema(description = "Montant de la réservation", example = "15.00")
        BigDecimal amount,

        @Schema(description = "Statut de la réservation", example = "CONFIRMED")
        String status,

        @Schema(description = "Indique si la réservation est remboursable", example = "true")
        boolean refundable,

        @Schema(description = "Indique si la réservation est annulée", example = "false")
        boolean cancelled,

        @Schema(description = "Indique si la réservation a déjà été payée", example = "false")
        boolean paid
) {
    /**
     * Vérifie si la réservation est confirmée.
     *
     * @return {@code true} si le statut est "CONFIRMED"
     */
    public boolean isConfirmed() {
        return "CONFIRMED".equalsIgnoreCase(status);
    }

    /**
     * Vérifie si la réservation est valide pour un paiement.
     *
     * <p>Une réservation est valide pour paiement si elle est confirmée,
     * non annulée et pas encore payée.</p>
     *
     * @return {@code true} si la réservation peut être payée
     */
    public boolean isValidForPayment() {
        return isConfirmed() && !cancelled && !paid;
    }

    /**
     * Vérifie si le montant correspond au montant attendu.
     *
     * @param expectedAmount montant à comparer
     * @return {@code true} si les montants sont égaux
     */
    public boolean hasMatchingAmount(BigDecimal expectedAmount) {
        return amount != null && expectedAmount != null 
                && amount.compareTo(expectedAmount) == 0;
    }
}
