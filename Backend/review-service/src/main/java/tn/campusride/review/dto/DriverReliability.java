package tn.campusride.review.dto;

import java.math.BigDecimal;

public record DriverReliability(long driverId, Status status, Integer score, Reason reason,
                                String accountStatus, Boolean driverRole, String verificationStatus,
                                Bookings bookings, Feedback feedback) {
    public enum Status { FIABLE, A_SURVEILLER, NON_ELIGIBLE, INCOMPLET }

    public enum Reason {
        SCORED, ACCOUNT_DISABLED, DRIVER_ROLE_REQUIRED, DRIVER_NOT_VERIFIED,
        USER_NOT_FOUND, USER_UNAVAILABLE, VEHICLE_UNAVAILABLE,
        BOOKING_SOURCE_DISABLED, BOOKING_UNAVAILABLE, INVALID_BOOKINGS,
        NO_COMPLETED_BOOKINGS, NO_VISIBLE_REVIEWS
    }

    public record Bookings(int completed, int cancelled) {}
    public record Feedback(int reviewCount, BigDecimal averageRating, long confirmedReports,
                           long distinctReportedReviews) {}
}
