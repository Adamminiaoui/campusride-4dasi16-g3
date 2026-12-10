package tn.campusride.payment.dto;

import java.math.BigDecimal;

/**
 * DTO de synthèse des paiements et remboursements pour un utilisateur.
 */
public record PaymentSummaryResponse(
        BigDecimal totalPaid,
        BigDecimal totalRefunded,
        long paymentCount,
        long refundCount
) {
}
