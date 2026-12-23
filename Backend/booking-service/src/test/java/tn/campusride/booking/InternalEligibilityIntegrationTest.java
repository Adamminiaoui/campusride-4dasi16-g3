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

/** GET /internal/bookings/eligibility over real HTTP: key check, validation and review rules. */
@ActiveProfiles("crud")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:eligibility-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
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
class InternalEligibilityIntegrationTest {
    private static final long RIDE = 7, DRIVER = 20, ALICE = 12, BOB = 15, CAROL = 16, OUTSIDER = 99;
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired BookingRepository bookings;
    @Autowired BookingStatusHistoryRepository histories;

    @BeforeEach
    void seed() {
        histories.deleteAll();
        bookings.deleteAll();
        save(ALICE, BookingStatus.COMPLETED);   // finished the ride
        save(BOB, BookingStatus.CONFIRMED);     // ride not finished for Bob
        save(CAROL, BookingStatus.CANCELLED);   // Carol cancelled...
    }

    @Test
    void refusesCallsWithoutTheRightKey() throws Exception {
        HttpResponse<String> noKey = get("rideId=7&authorId=12&targetId=20", null);
        assertThat(noKey.statusCode()).isEqualTo(401);
        assertThat(noKey.body()).contains("\"status\":401", "\"error\":\"Unauthorized\"", "\"timestamp\"");
        assertThat(get("rideId=7&authorId=12&targetId=20", "wrong-key").statusCode()).isEqualTo(401);
    }

    @Test
    void rejectsMissingOrInvalidParameters() throws Exception {
        HttpResponse<String> missing = get("rideId=7&authorId=12", "test-internal-key");
        assertThat(missing.statusCode()).isEqualTo(400);
        assertThat(missing.body()).contains("targetId");
        assertThat(get("rideId=7&authorId=-1&targetId=20", "test-internal-key").statusCode()).isEqualTo(400);
        assertThat(get("rideId=abc&authorId=12&targetId=20", "test-internal-key").statusCode()).isEqualTo(400);
    }

    @Test
    void driverAndCompletedPassengerCanReviewEachOther() throws Exception {
        assertThat(check(ALICE, DRIVER)).contains("\"eligible\":true", "\"authorRole\":\"PASSENGER\"",
            "\"targetRole\":\"DRIVER\"", "\"reason\":null");
        assertThat(check(DRIVER, ALICE)).contains("\"eligible\":true", "\"authorRole\":\"DRIVER\"",
            "\"targetRole\":\"PASSENGER\"");
    }

    @Test
    void explainsEveryRefusal() throws Exception {
        assertThat(check(ALICE, ALICE)).contains("\"eligible\":false", "\"reason\":\"SAME_USER\"");
        assertThat(check(OUTSIDER, DRIVER)).contains("\"eligible\":false", "\"reason\":\"NOT_PARTICIPANT\"",
            "\"authorRole\":null");
        assertThat(check(ALICE, BOB)).contains("\"eligible\":false", "\"reason\":\"PASSENGER_TO_PASSENGER\"");
        assertThat(check(BOB, DRIVER)).contains("\"eligible\":false", "\"reason\":\"BOOKING_NOT_COMPLETED\"");
        assertThat(check(DRIVER, CAROL)).contains("\"eligible\":false", "\"reason\":\"BOOKING_CANCELLED\"");
    }

    @Test
    void unknownRideHasNoParticipant() throws Exception {
        HttpResponse<String> response = get("rideId=404&authorId=12&targetId=20", "test-internal-key");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"eligible\":false", "\"reason\":\"NOT_PARTICIPANT\"");
    }

    @Test
    void aCompletedRebookingWinsOverAnEarlierCancellation() throws Exception {
        save(CAROL, BookingStatus.COMPLETED);   // ...then booked again and took the ride
        assertThat(check(CAROL, DRIVER)).contains("\"eligible\":true");
    }

    private String check(long author, long target) throws Exception {
        HttpResponse<String> response = get("rideId=" + RIDE + "&authorId=" + author + "&targetId=" + target,
            "test-internal-key");
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private HttpResponse<String> get(String query, String key) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:" + port + "/internal/bookings/eligibility?" + query)).GET();
        if (key != null) request.header("X-Internal-Key", key);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void save(long passengerId, BookingStatus status) {
        Booking booking = new Booking();
        booking.setRideId(RIDE);
        booking.setDriverId(DRIVER);
        booking.setPassengerId(passengerId);
        booking.setSeats(1);
        booking.setTotalPrice(new BigDecimal("5.00"));
        booking.setStatus(status);
        booking.setCreatedAt(LocalDateTime.now());
        bookings.save(booking);
    }
}
