package tn.campusride.review.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;
import tn.campusride.review.client.RideSummaryClient;
import tn.campusride.review.client.RideSummaryClient.Booking;
import tn.campusride.review.dto.RideReviewSummary.*;
import tn.campusride.review.entity.*;
import static org.assertj.core.api.Assertions.assertThat;
import static tn.campusride.review.service.RideReviewSummaryService.calculate;

class RideReviewSummaryServiceTest {
    private final Ride ride = new Ride(10L, 1L, "Tunis", "Ariana", null, "COMPLETED");
    private final Booking passenger = new Booking(10L, 1L, 2L, "COMPLETED");

    @Test void withoutInternalKeyBookingIsNotCalled() {
        var client = new RideSummaryClient(RestClient.builder(), "", "http://127.0.0.1:1", "");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.bookings(10))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("Booking indisponible");
    }

    private Review review(long author, long target, int rating, ReviewStatus status) {
        var r = new Review();
        r.setAuthorId(author);
        r.setTargetUserId(target);
        r.setRating(rating);
        r.setStatus(status);
        return r;
    }

    @Test void eachCompletedPassengerCountsOnceAndOtherRidesAreIgnored() {
        var bookings = new Booking[]{passenger, passenger, new Booking(10L, 1L, 2L, "CONFIRMED"),
                new Booking(10L, 1L, 3L, "CANCELLED"), new Booking(11L, 1L, 4L, "COMPLETED")};
        var stats = calculate(ride, bookings, List.of()).statistics();
        assertThat(stats.passengerIds()).containsExactly(2L);
        assertThat(stats.possible()).isEqualTo(2);
        assertThat(stats.missing()).isEqualTo(2);
        assertThat(stats.averageRating()).isNull();
        assertThat(stats.completionRate()).isZero();
    }

    @Test void hiddenReviewsBlockRepostingWithoutChangingTheAverage() {
        var stats = calculate(ride, new Booking[]{passenger}, List.of(
                review(1, 2, 1, ReviewStatus.HIDDEN), review(2, 1, 5, ReviewStatus.VISIBLE))).statistics();
        assertThat(stats.received()).isEqualTo(2);
        assertThat(stats.completionRate()).isEqualByComparingTo("100");
        assertThat(stats.visible()).isOne();
        assertThat(stats.averageRating()).isEqualByComparingTo("5");
        assertThat(stats.missingEvaluations()).isEmpty();
    }

    @Test void noEligiblePassengerHasNoRateOrAverage() {
        var result = calculate(ride, new Booking[]{new Booking(10L, 1L, 3L, "CANCELLED")}, List.of());
        assertThat(result.state()).isEqualTo(State.NO_PARTICIPANTS);
        assertThat(result.statistics().possible()).isZero();
        assertThat(result.statistics().completionRate()).isNull();
        assertThat(result.statistics().averageRating()).isNull();
    }

    @ParameterizedTest @ValueSource(strings = {"PENDING", "CONFIRMED", "UNKNOWN"})
    void unresolvedBookingPreventsStatistics(String status) {
        var result = calculate(ride, new Booking[]{new Booking(10L, 1L, 3L, status)}, List.of());
        assertThat(result.state()).isEqualTo(State.INCOMPLETE_BOOKINGS);
        assertThat(result.statistics()).isNull();
    }

    @Test void conflictingDriverPreventsStatistics() {
        assertThat(calculate(ride, new Booking[]{new Booking(10L, 7L, 2L, "COMPLETED")},
                List.of()).statistics()).isNull();
    }

    @Test void duplicateSelfOrPassengerPairsPreventStatistics() {
        var valid = review(1, 2, 5, ReviewStatus.VISIBLE);
        for (var invalid : List.of(valid, review(2, 2, 5, ReviewStatus.VISIBLE), review(2, 3, 3, ReviewStatus.VISIBLE))) {
            var result = calculate(ride, new Booking[]{passenger, new Booking(10L, 1L, 3L, "COMPLETED")},
                    List.of(valid, invalid));
            assertThat(result.state()).isEqualTo(State.INCONSISTENT_REVIEWS);
            assertThat(result.statistics()).isNull();
        }
    }
}
