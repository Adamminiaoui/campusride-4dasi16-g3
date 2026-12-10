package tn.campusride.payment.dto;

import tn.campusride.payment.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO de réponse renvoyé au client pour un paiement.
 */
public record PaymentResponse(
        Long id,
        Long bookingId,
        Long payerId,
        BigDecimal amount,
        String cardLast4,
        PaymentStatus status,
        LocalDateTime paymentDate
) {
}
