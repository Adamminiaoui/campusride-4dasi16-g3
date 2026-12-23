package tn.campusride.review.service;

import java.math.BigDecimal;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.web.client.RestClient;
import tn.campusride.review.client.DriverReliabilityClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tn.campusride.review.client.DriverReliabilityClient.*;
import tn.campusride.review.dto.DriverReliability.*;
import static org.assertj.core.api.Assertions.*;
import static tn.campusride.review.service.DriverReliabilityService.*;

class DriverReliabilityServiceTest {
    @Test void disabledSourceDoesNotAttemptDiscovery() {
        var provider = new DefaultListableBeanFactory().getBeanProvider(LoadBalancerClient.class);
        var client = new DriverReliabilityClient(RestClient.builder(), provider, "", "", "", false);
        assertThatThrownBy(client::bookings).isInstanceOf(DataUnavailable.class)
                .hasMessage("BOOKING_SOURCE_DISABLED");
    }

    @ParameterizedTest
    @CsvSource({"5,1,0,0,100", "4,3,1,0,80", "4,3,1,1,70", "4,2,1,1,69",
                "1,1,1,3,0", "5,1,0,10,70", "4.50,1,1,0,86"})
    void scoreUsesOneFinalRounding(BigDecimal average, int completed, int cancelled, long incidents, int expected) {
        assertThat(score(new Bookings(completed, cancelled), new Feedback(2, average, incidents, incidents)))
                .isEqualTo(expected);
    }

    @Test void onlyFinalReservationsOfThisDriverCount() {
        assertThat(aggregate(8, new Booking[]{new Booking(1L, 8L, "COMPLETED"),
                new Booking(2L, 8L, "CANCELLED"), new Booking(3L, 8L, "PENDING"),
                new Booking(4L, 8L, "CONFIRMED"), new Booking(5L, 9L, "COMPLETED")}))
                .isEqualTo(new Bookings(1, 1));
    }

    @Test void invalidOrDuplicateRowsCannotProduceStats() {
        Booking ok = new Booking(1L, 8L, "COMPLETED");
        for (var row : new Booking[]{ok, null, new Booking(2L, null, "CANCELLED"),
                new Booking(2L, 8L, "UNKNOWN"), new Booking(null, 8L, "CONFIRMED")}) {
            assertThatThrownBy(() -> aggregate(8, new Booking[]{ok, row})).isInstanceOf(DataUnavailable.class);
        }
    }
}
