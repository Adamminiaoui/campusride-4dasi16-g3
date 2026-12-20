package tn.campusride.review.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RideReviewSummary(Ride ride, State state, Statistics statistics) {
    public enum State {
        COMPLETE, NO_PARTICIPANTS, NOT_COMPLETED, PARTICIPANT_LIST_UNAVAILABLE,
        INCOMPLETE_RIDE, INCOMPLETE_BOOKINGS, INCONSISTENT_REVIEWS
    }

    public record Ride(Long id, Long driverId, String departureCity, String destinationCity,
                       LocalDateTime departureTime, String status) {}

    public record Evaluation(Long authorId, Long targetUserId) {}

    public record Statistics(List<Long> passengerIds, int possible, int received, int missing,
                             int visible, BigDecimal averageRating, BigDecimal completionRate,
                             List<Evaluation> missingEvaluations) {}
}
