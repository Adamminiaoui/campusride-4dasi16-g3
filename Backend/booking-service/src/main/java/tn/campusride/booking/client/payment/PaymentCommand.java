package tn.campusride.booking.client.payment;

import java.math.BigDecimal;

/**
 * Body of POST /internal/payments (Payment P-S1). The card number is only passed through to Payment:
 * Booking never stores it, and toString() masks it so it cannot reach a log by accident.
 */
public record PaymentCommand(Long bookingId, Long userId, Long rideId, BigDecimal amount, String cardNumber) {

    @Override
    public String toString() {
        return "PaymentCommand[bookingId=" + bookingId + ", userId=" + userId + ", rideId=" + rideId
                + ", amount=" + amount + ", card=" + masked(cardNumber) + "]";
    }

    static String masked(String card) {
        if (card == null || card.length() < 4) return "****";
        return "****" + card.substring(card.length() - 4);
    }
}
