package tn.campusride.review;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.campusride.review.entity.Review;
import tn.campusride.review.repository.ReviewRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:b1;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "review.booking.internal-key=b1-local"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RideSummaryIntegrationTest {
    private static final String PATH = "/api/admin/reviews/rides/{rideId}/summary";
    private static HttpServer server;
    private static final AtomicInteger rides = new AtomicInteger(), bookings = new AtomicInteger();
    private static volatile int rideCode, bookingCode;
    private static volatile String status, rows;
    @Autowired MockMvc mvc;
    @Autowired ReviewRepository reviews;

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry properties) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                var headers = exchange.getRequestHeaders();
                var key = headers.getFirst("X-Internal-Key");
                var path = exchange.getRequestURI().toString();
                boolean ride = path.equals("/internal/rides/10") && "b1-local".equals(key);
                boolean booking = path.equals("/internal/bookings/ride/10/participants") && "b1-local".equals(key);
                if ((!ride && !booking) || headers.containsKey("Authorization") || !exchange.getRequestMethod().equals("GET")) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                (ride ? rides : bookings).incrementAndGet();
                String body = ride ? """
                        {"id":10,"driverId":1,"departureCity":"Tunis","destinationCity":"Ariana",
                         "departureTime":"2026-01-02T10:00:00","totalSeats":4,"status":"%s"}
                        """.formatted(status) : rows;
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(ride ? rideCode : bookingCode, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        properties.add("RIDE_URL", () -> base);
        properties.add("review.booking.base-url", () -> base);
    }

    @AfterAll static void stop() { server.stop(0); }

    @BeforeEach void reset() {
        reviews.deleteAll();
        rides.set(0);
        bookings.set(0);
        rideCode = bookingCode = 200;
        status = "COMPLETED";
        rows = "[]";
    }

    private ResultActions admin(long id) throws Exception {
        return mvc.perform(get(PATH, id).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    private void save(long ride, long author, long target, int rating) {
        Review r = new Review();
        r.setRideId(ride);
        r.setAuthorId(author);
        r.setTargetUserId(target);
        r.setRating(rating);
        reviews.saveAndFlush(r);
    }

    @Test void combinesTwoServicesAndLocalReviews() throws Exception {
        rows = """
                [{"id":1,"rideId":10,"driverId":1,"passengerId":2,"status":"COMPLETED","seats":2},
                 {"id":2,"rideId":10,"driverId":1,"passengerId":3,"status":"COMPLETED","seats":1},
                 {"id":3,"rideId":10,"driverId":1,"passengerId":4,"status":"COMPLETED","seats":1}]
                """;
        save(10, 1, 2, 4);
        save(10, 3, 1, 5);
        save(11, 1, 4, 1);
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("COMPLETE"))
                .andExpect(jsonPath("$.ride.departureCity").value("Tunis"))
                .andExpect(jsonPath("$.statistics.possible").value(6))
                .andExpect(jsonPath("$.statistics.received").value(2))
                .andExpect(jsonPath("$.statistics.missing").value(4))
                .andExpect(jsonPath("$.statistics.missingEvaluations[0].authorId").value(2))
                .andExpect(jsonPath("$.statistics.averageRating").value(4.5))
                .andExpect(jsonPath("$.statistics.completionRate").value(33.33));
        assertThat(rides.get()).isOne();
        assertThat(bookings.get()).isOne();
    }

    @Test void rejectsBeforePartnerCalls() throws Exception {
        mvc.perform(get(PATH, 10)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH, 10).with(jwt())).andExpect(status().isForbidden());
        admin(0).andExpect(status().isBadRequest());
        assertThat(rides.get() + bookings.get()).isZero();
    }

    @ParameterizedTest @ValueSource(strings = {"CANCELLED", "PUBLISHED", "FULL"})
    void unfinishedRideSkipsBooking(String state) throws Exception {
        status = state;
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("NOT_COMPLETED"))
                .andExpect(jsonPath("$.statistics").doesNotExist());
        assertThat(bookings.get()).isZero();
    }

    @Test void missingRide() throws Exception {
        rideCode = 404;
        admin(10).andExpect(status().isNotFound());
        assertThat(bookings.get()).isZero();
    }

    @Test void unknownRideStateDoesNotProduceStatistics() throws Exception {
        status = "UNKNOWN";
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("INCOMPLETE_RIDE"))
                .andExpect(jsonPath("$.statistics").doesNotExist());
        assertThat(bookings.get()).isZero();
    }

    @Test void malformedBookingPayloadIsNotAnEmptyRide() throws Exception {
        rows = "{broken";
        admin(10).andExpect(status().isServiceUnavailable());
    }

    @Test void upstreamFailures() throws Exception {
        rideCode = 503;
        admin(10).andExpect(status().isServiceUnavailable());
        rideCode = 200;
        bookingCode = 500;
        admin(10).andExpect(status().isServiceUnavailable());
    }

    @Test void noListIsDifferentFromEmptyList() throws Exception {
        bookingCode = 404;
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("PARTICIPANT_LIST_UNAVAILABLE"))
                .andExpect(jsonPath("$.statistics").doesNotExist());
        bookingCode = 200;
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("NO_PARTICIPANTS"));
        rows = "[{}]";
        admin(10).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("INCOMPLETE_BOOKINGS"))
                .andExpect(jsonPath("$.statistics").doesNotExist());
    }
}
