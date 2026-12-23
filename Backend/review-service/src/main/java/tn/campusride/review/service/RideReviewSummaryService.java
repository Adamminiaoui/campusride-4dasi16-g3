package tn.campusride.review.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.stereotype.Service;
import tn.campusride.review.client.RideSummaryClient;
import tn.campusride.review.client.RideSummaryClient.Booking;
import tn.campusride.review.dto.RideReviewSummary;
import tn.campusride.review.dto.RideReviewSummary.*;
import tn.campusride.review.entity.Review;
import tn.campusride.review.entity.ReviewStatus;
import tn.campusride.review.repository.ReviewRepository;
import static tn.campusride.review.dto.RideReviewSummary.State.*;

@Service
public class RideReviewSummaryService {
    private final RideSummaryClient client;
    private final ReviewRepository reviews;

    public RideReviewSummaryService(RideSummaryClient client, ReviewRepository reviews) {
        this.client = client;
        this.reviews = reviews;
    }

    public RideReviewSummary get(long rideId) {
        if (rideId <= 0) throw new IllegalArgumentException("Trajet invalide");
        Ride ride = client.ride(rideId);
        if (ride.driverId() == null || ride.driverId() <= 0 || ride.status() == null
                || ride.departureTime() == null || ride.departureCity() == null || ride.departureCity().isBlank()
                || ride.destinationCity() == null || ride.destinationCity().isBlank()
                || !Set.of("PUBLISHED", "FULL", "CANCELLED", "COMPLETED").contains(ride.status())) {
            return new RideReviewSummary(ride, INCOMPLETE_RIDE, null);
        }
        if (!"COMPLETED".equals(ride.status())) return new RideReviewSummary(ride, NOT_COMPLETED, null);
        Booking[] bookings = client.bookings(rideId);
        if (bookings == null) return new RideReviewSummary(ride, PARTICIPANT_LIST_UNAVAILABLE, null);
        return calculate(ride, bookings, reviews.findByRideId(rideId));
    }

    static RideReviewSummary calculate(Ride ride, Booking[] bookings, List<Review> existing) {
        Set<Long> passengers = new TreeSet<>();
        Set<Long> unsettled = new HashSet<>();
        for (Booking booking : bookings) {
            if (booking == null || booking.rideId() == null || booking.rideId() <= 0) {
                return new RideReviewSummary(ride, INCOMPLETE_BOOKINGS, null);
            }
            if (!ride.id().equals(booking.rideId())) continue;
            Long passenger = booking.passengerId();
            if (!ride.driverId().equals(booking.driverId()) || passenger == null || passenger <= 0
                    || passenger.equals(ride.driverId()) || booking.status() == null) {
                return new RideReviewSummary(ride, INCOMPLETE_BOOKINGS, null);
            }
            switch (booking.status()) {
                case "COMPLETED" -> passengers.add(passenger);
                case "PENDING", "CONFIRMED" -> unsettled.add(passenger);
                case "CANCELLED" -> { }
                default -> { return new RideReviewSummary(ride, INCOMPLETE_BOOKINGS, null); }
            }
        }
        // A1 gives COMPLETED precedence over other bookings for the same passenger.
        if (!passengers.containsAll(unsettled)) return new RideReviewSummary(ride, INCOMPLETE_BOOKINGS, null);

        Set<Evaluation> missing = new LinkedHashSet<>();
        for (Long passenger : passengers) {
            missing.add(new Evaluation(ride.driverId(), passenger));
            missing.add(new Evaluation(passenger, ride.driverId()));
        }
        int possible = missing.size();
        long total = 0;
        int visible = 0;
        for (Review review : existing) {
            if (!missing.remove(new Evaluation(review.getAuthorId(), review.getTargetUserId()))
                    || review.getStatus() == null || review.getRating() == null
                    || review.getRating() < 1 || review.getRating() > 5) {
                return new RideReviewSummary(ride, INCONSISTENT_REVIEWS, null);
            }
            // A hidden review still occupies its unique author/target pair in A1.
            if (review.getStatus() == ReviewStatus.VISIBLE) {
                total += review.getRating();
                visible++;
            }
        }
        int received = possible - missing.size();
        var statistics = new Statistics(List.copyOf(passengers), possible, received, missing.size(),
                visible, ratio(total, visible), ratio(100L * received, possible), List.copyOf(missing));
        return new RideReviewSummary(ride, possible == 0 ? NO_PARTICIPANTS : COMPLETE, statistics);
    }

    private static BigDecimal ratio(long numerator, int denominator) {
        return denominator == 0 ? null : BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }
}
