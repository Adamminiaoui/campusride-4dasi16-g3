package tn.userservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import tn.userservice.client.PaymentSummaryResponse;

/** Une section nulle est citee dans unavailableSections. */
public record DashboardResponse(Long userId, String firstName, BigDecimal averageRating, int reviewCount, String trustLevel,
        List<Map<String, Object>> bookings, PaymentSummaryResponse payments, List<PendingReviewItem> reviewsToWrite,
        List<String> unavailableSections) {
    public record PendingReviewItem(Long rideId, Long targetUserId, Instant expiresAt) {}
}
