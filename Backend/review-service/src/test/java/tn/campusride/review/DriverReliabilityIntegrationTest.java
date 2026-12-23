package tn.campusride.review;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.campusride.review.entity.*;
import tn.campusride.review.repository.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:b2;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "USER_URL=", "VEHICLE_DRIVER_URL=", "review.booking.base-url=", "B2_BOOKING_CRUD_ENABLED=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DriverReliabilityIntegrationTest {
    private static final String PATH = "/api/admin/drivers/{id}/reliability";
    private static final String USER = "/internal/users/8";
    private static final String DRIVER = "/internal/drivers/8/status";
    private static final String BOOKINGS = "/dev/bookings";
    @Autowired MockMvc mvc;
    @Autowired ReviewRepository reviews;
    @Autowired ReportRepository reports;
    @MockitoBean LoadBalancerClient balancer;
    private HttpServer server;
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final List<String> calls = new CopyOnWriteArrayList<>();

    @BeforeEach void setup() throws Exception {
        reports.deleteAll();
        reviews.deleteAll();
        bodies.put(USER, """
                {"id":8,"status":"ACTIVE","roles":["PASSENGER","DRIVER"],"firstName":"Test","lastName":"Local"}
                """);
        bodies.put(DRIVER, """
                {"userId":8,"verificationStatus":"VERIFIED","vehicleCount":1}
                """);
        bodies.put(BOOKINGS, """
                [{"id":1,"driverId":8,"status":"COMPLETED","rideId":10,"passengerId":2},
                 {"id":2,"driverId":8,"status":"CANCELLED","rideId":11,"passengerId":3}]
                """);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().toString();
                calls.add(path);
                if (!"GET".equals(exchange.getRequestMethod()) || exchange.getRequestHeaders().containsKey("Authorization")
                        || exchange.getRequestHeaders().containsKey("X-Internal-Key")) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                String body = bodies.get(path);
                if (body == null || body.isEmpty()) {
                    exchange.sendResponseHeaders(body == null ? 404 : 503, -1);
                    return;
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        for (String name : List.of("user-service", "vehicle-driver-service", "booking-service")) {
            when(balancer.choose(name)).thenReturn(new DefaultServiceInstance(
                    "test", name, "127.0.0.1", server.getAddress().getPort(), false));
        }
    }

    @AfterEach void stop() { server.stop(0); }

    private ResultActions admin(long id) throws Exception {
        return mvc.perform(get(PATH, id).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    private long review(long author, long target, int rating, ReviewStatus status) {
        var r = new Review();
        r.setAuthorId(author);
        r.setTargetUserId(target);
        r.setRating(rating);
        r.setStatus(status);
        r.setRideId(10L);
        return reviews.saveAndFlush(r).getId();
    }

    private void report(long reviewId, long reporter, ReportStatus status) {
        var r = new Report();
        r.setReviewId(reviewId);
        r.setReporterId(reporter);
        r.setReason("Test B2");
        r.setStatus(status);
        reports.saveAndFlush(r);
    }

    @Test void combinesThreeServicesAndReviewWithoutDoublePenalty() throws Exception {
        review(2, 8, 4, ReviewStatus.VISIBLE);
        long other = review(3, 8, 1, ReviewStatus.HIDDEN);
        report(other, 9, ReportStatus.ACCEPTED);
        long own = review(8, 2, 3, ReviewStatus.HIDDEN);
        report(own, 4, ReportStatus.ACCEPTED);
        report(own, 5, ReportStatus.ACCEPTED);
        report(own, 6, ReportStatus.DISMISSED);
        report(own, 7, ReportStatus.OPEN);
        admin(8).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("A_SURVEILLER"))
                .andExpect(jsonPath("$.score").value(67))
                .andExpect(jsonPath("$.bookings.completed").value(1))
                .andExpect(jsonPath("$.bookings.cancelled").value(1))
                .andExpect(jsonPath("$.feedback.reviewCount").value(1))
                .andExpect(jsonPath("$.feedback.confirmedReports").value(2))
                .andExpect(jsonPath("$.feedback.distinctReportedReviews").value(1));
        assertThat(calls).containsExactly(USER, DRIVER, BOOKINGS);
    }

    @Test void reliable() throws Exception {
        review(2, 8, 5, ReviewStatus.VISIBLE);
        admin(8).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FIABLE"))
                .andExpect(jsonPath("$.score").value(95));
    }

    @Test void thresholdOfSeventyIsReliable() throws Exception {
        review(2, 8, 4, ReviewStatus.VISIBLE);
        report(review(8, 2, 2, ReviewStatus.HIDDEN), 4, ReportStatus.ACCEPTED);
        bodies.put(BOOKINGS, """
                [{"id":1,"driverId":8,"status":"COMPLETED"},{"id":2,"driverId":8,"status":"COMPLETED"},
                 {"id":3,"driverId":8,"status":"COMPLETED"},{"id":4,"driverId":8,"status":"CANCELLED"}]
                """);
        admin(8).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(70))
                .andExpect(jsonPath("$.status").value("FIABLE"));
    }

    @Test void discoveryFailureDoesNotBecomeARejection() throws Exception {
        when(balancer.choose("vehicle-driver-service")).thenReturn(null);
        noScore("INCOMPLET", "VEHICLE_UNAVAILABLE");
        assertThat(calls).containsExactly(USER);
    }

    @Test void adminOnlyAndPositiveId() throws Exception {
        mvc.perform(get(PATH, 8)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH, 8).with(jwt())).andExpect(status().isForbidden());
        admin(0).andExpect(status().isBadRequest());
        assertThat(calls).isEmpty();
    }

    private void noScore(String state, String reason) throws Exception {
        admin(8).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(state))
                .andExpect(jsonPath("$.reason").value(reason)).andExpect(jsonPath("$.score").doesNotExist());
    }

    @Test void disabledAndNonDriverStopEarly() throws Exception {
        String active = bodies.get(USER);
        bodies.put(USER, active.replace("ACTIVE", "DISABLED"));
        noScore("NON_ELIGIBLE", "ACCOUNT_DISABLED");
        bodies.put(USER, active.replace("DRIVER", "ADMIN"));
        noScore("NON_ELIGIBLE", "DRIVER_ROLE_REQUIRED");
        assertThat(calls).containsExactly(USER, USER);
    }

    @ParameterizedTest @ValueSource(strings = {"NONE", "REJECTED", "PENDING"})
    void unverified(String verification) throws Exception {
        bodies.put(DRIVER, bodies.get(DRIVER).replace("VERIFIED", verification));
        noScore("NON_ELIGIBLE", "DRIVER_NOT_VERIFIED");
        assertThat(calls).containsExactly(USER, DRIVER);
    }

    @Test void noHistoryOrNoReviewsIsNotAPenalty() throws Exception {
        noScore("INCOMPLET", "NO_VISIBLE_REVIEWS");
        bodies.put(BOOKINGS, "[]");
        noScore("INCOMPLET", "NO_COMPLETED_BOOKINGS");
    }

    @Test void missingOrMalformedData() throws Exception {
        String active = bodies.remove(USER);
        noScore("INCOMPLET", "USER_NOT_FOUND");
        bodies.put(USER, active.replace("roles", "unknown"));
        noScore("INCOMPLET", "USER_UNAVAILABLE");
        bodies.put(USER, active);
        bodies.put(BOOKINGS, "[{}]");
        noScore("INCOMPLET", "INVALID_BOOKINGS");
        bodies.put(DRIVER, bodies.get(DRIVER).replace("8", "9"));
        noScore("INCOMPLET", "VEHICLE_UNAVAILABLE");
    }

    @Test void allPartnerFailuresKeepScoreNull() throws Exception {
        review(2, 8, 5, ReviewStatus.VISIBLE);
        bodies.put(BOOKINGS, "");
        noScore("INCOMPLET", "BOOKING_UNAVAILABLE");
        bodies.put(DRIVER, "");
        noScore("INCOMPLET", "VEHICLE_UNAVAILABLE");
        bodies.put(USER, "");
        noScore("INCOMPLET", "USER_UNAVAILABLE");
    }
}
