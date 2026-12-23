package tn.campusride.booking.client.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/** PaymentResponse returned by Payment (only the last 4 digits of the card). Dates stay text: Booking only displays them. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentInfo(Long id, Long bookingId, Long payerId, BigDecimal amount, String cardLast4,
                          String status, String paymentDate) {

    /** Payment's enum: PENDING, SUCCESS, COMPLETED, FAILED, REFUNDED. */
    public boolean isPaid() {
        return "COMPLETED".equals(status) || "SUCCESS".equals(status);
    }
}
