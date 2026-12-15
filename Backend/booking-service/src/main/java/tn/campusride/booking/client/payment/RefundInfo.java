package tn.campusride.booking.client.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/** InternalRefundResponse returned by POST /internal/payments/refund. alreadyRefunded=true on a repeated call. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RefundInfo(Long id, Long paymentId, Long bookingId, BigDecimal amount, String reason,
                         String status, boolean alreadyRefunded, String refundedAt) {}
