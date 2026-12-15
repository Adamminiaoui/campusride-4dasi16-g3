package tn.campusride.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.booking.repository.BookingStatusHistoryRepository;

/** GET /internal/bookings/{id} (Payment P-S2) over real HTTP. */
@ActiveProfiles("crud")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:booking-by-id-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.config.import=",
    "server.address=127.0.0.1",
    "eureka.client.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "booking.internal-key=test-internal-key"
})
class InternalBookingByIdIntegrationTest {
    private static final String KEY = "test-internal-key";
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired BookingRepository bookings;
    @Autowired BookingStatusHistoryRepository histories;
    private Booking confirmed;

    @BeforeEach
    void seed() {
        histories.deleteAll();
        bookings.deleteAll();
        Booking booking = new Booking();
        booking.setRideId(2L);
        booking.setDriverId(4L);
        booking.setPassengerId(1L);
        booking.setSeats(2);
        booking.setTotalPrice(new BigDecimal("10.00"));
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreatedAt(LocalDateTime.of(2026, 12, 15, 9, 30));
        confirmed = bookings.save(booking);
    }

    @Test
    void returnsTheProposedFields() throws Exception {
        HttpResponse<String> response = get(String.valueOf(confirmed.getId()), KEY);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
            .contains("\"id\":" + confirmed.getId(), "\"rideId\":2", "\"driverId\":4", "\"passengerId\":1",
                "\"seats\":2", "\"totalPrice\":10.00", "\"status\":\"CONFIRMED\"", "\"createdAt\":\"2026-12-15T09:30:00\"");
    }

    @Test
    void unknownBookingIs404InTheTeamFormat() throws Exception {
        HttpResponse<String> response = get("999999", KEY);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"status\":404", "\"error\":\"Not Found\"", "\"message\"", "\"timestamp\"");
    }

    @Test
    void refusesCallsWithoutTheRightKey() throws Exception {
        assertThat(get(String.valueOf(confirmed.getId()), null).statusCode()).isEqualTo(401);
        assertThat(get(String.valueOf(confirmed.getId()), "wrong").statusCode()).isEqualTo(401);
    }

    @Test
    void rejectsInvalidIds() throws Exception {
        assertThat(get("0", KEY).statusCode()).isEqualTo(400);
        assertThat(get("-3", KEY).statusCode()).isEqualTo(400);
        assertThat(get("abc", KEY).statusCode()).isEqualTo(400);
    }

    @Test
    void eligibilityIsNotMistakenForAnId() throws Exception {
        HttpResponse<String> response = get("eligibility?rideId=2&authorId=1&targetId=4", KEY);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"eligible\"");
    }

    private HttpResponse<String> get(String path, String key) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:" + port + "/internal/bookings/" + path)).GET();
        if (key != null) request.header("X-Internal-Key", key);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
