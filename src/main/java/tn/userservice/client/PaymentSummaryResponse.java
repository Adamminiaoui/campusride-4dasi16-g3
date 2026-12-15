package tn.userservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentSummaryResponse(
        Long userId,
        BigDecimal totalSpent,
        BigDecimal totalRefunded,
        Integer paymentCount,
        Integer refundCount) {
}