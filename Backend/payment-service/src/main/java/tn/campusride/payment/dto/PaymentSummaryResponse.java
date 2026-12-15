package tn.campusride.payment.dto;

import java.math.BigDecimal;

/**
 * DTO de synthèse financière des paiements et remboursements d'un utilisateur.
 */
public record PaymentSummaryResponse(
        Long userId,
        BigDecimal totalSpent,
        BigDecimal totalRefunded,
        Integer paymentCount,
        Integer refundCount
) {
}
