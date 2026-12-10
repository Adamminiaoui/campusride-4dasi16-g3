package tn.campusride.payment.dto;

import tn.campusride.payment.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO de réponse renvoyé au client pour une transaction.
 */
public record TransactionResponse(
        Long id,
        Long paymentId,
        TransactionType type,
        BigDecimal amount,
        Boolean success,
        String message,
        LocalDateTime transactionDate
) {
}
