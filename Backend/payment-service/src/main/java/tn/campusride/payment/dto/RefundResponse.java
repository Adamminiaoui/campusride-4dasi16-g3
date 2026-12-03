package tn.campusride.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO de réponse renvoyé au client pour un remboursement.
 *
 * Implémenté en {@code record} : immuable, sans boilerplate.
 *
 * Expose tous les champs publics de l'entité Refund.
 * {@code refundedBy} peut être null en attendant l'intégration JWT.
 * {@code refundedAt} est en ISO 8601 grâce à la configuration Jackson
 * {@code spring.jackson.datatype.datetime.write-dates-as-timestamps=false}.
 */
public record RefundResponse(
        Long id,
        Long paymentId,
        BigDecimal amount,
        String reason,
        String refundedBy,
        LocalDateTime refundedAt
) {
}
