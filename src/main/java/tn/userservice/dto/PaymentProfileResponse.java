package tn.userservice.dto;

import java.math.BigDecimal;
import java.util.List;

public record PaymentProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String status,
        List<String> roles,
        BigDecimal totalSpent,
        BigDecimal totalRefunded,
        BigDecimal netSpent,
        Integer paymentCount,
        Integer refundCount,
        BigDecimal refundRate,
        String financialStatus,
        List<String> unavailableSections) {
}