package tn.campusride.review;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tn.campusride.review.dto.CreateReviewRequest;
import tn.campusride.review.repository.ReputationRepository;
import tn.campusride.review.repository.ReviewRepository;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:a1;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "review.booking.internal-key=a1-test-only",
        "review.security.user-id-claim=sub"
})
@Import(ReviewApplicationTest.TestJwtConfig.class)
class BookingEligibilityIntegrationTest {
    @Autowired TestRestTemplate http;
    @Autowired JwtEncoder encoder;
    @Autowired ReviewRepository reviews;
    @Autowired ReputationRepository reputations;
    private static HttpServer booking;
    private static final AtomicInteger calls = new AtomicInteger();
    private static volatile String decision;

    @DynamicPropertySource
    static void configureBooking(DynamicPropertyRegistry properties) throws IOException {
        booking = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        booking.createContext("/internal/bookings/eligibility", exchange -> {
            calls.incrementAndGet();
            boolean valid = exchange.getRequestMethod().equals("GET")
                    && exchange.getRequestURI().toString().equals(
                            "/internal/bookings/eligibility?rideId=10&authorId=2&targetId=5")
                    && "a1-test-only".equals(exchange.getRequestHeaders().getFirst("X-Internal-Key"))
                    && exchange.getRequestHeaders().getFirst("Authorization") == null;
            try (exchange) {
                if (!valid || decision == null) {
                    exchange.sendResponseHeaders(valid ? 503 : 400, -1);
                    return;
                }
                byte[] response = decision.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        booking.start();
        properties.add("review.booking.base-url", () -> "http://127.0.0.1:" + booking.getAddress().getPort());
    }

    @AfterAll static void stopBooking() { booking.stop(0); }

    @BeforeEach void reset() {
        // Un seul POST même sur 503, sans relance automatique du client HTTP de test.
        http.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        reviews.deleteAll();
        reputations.deleteAll();
        calls.set(0);
        decision = null;
    }

    private HttpStatusCode create(long targetId) {
        var claims = JwtClaimsSet.builder().issuer("https://issuer.test").audience(List.of("review-test"))
                .subject("2").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        var headers = new HttpHeaders();
        headers.setBearerAuth(encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue());
        var body = new CreateReviewRequest(10L, targetId, 4, "Avis A1");
        return http.postForEntity("/api/reviews", new HttpEntity<>(body, headers), String.class).getStatusCode();
    }

    @Test void approvedOnceThenDuplicateIsRejectedLocally() {
        decision = """
                {"eligible":true,"rideId":10,"authorRole":"PASSENGER","targetRole":"DRIVER","reason":null}
                """;
        assertThat(create(5)).isEqualTo(HttpStatus.CREATED);
        assertThat(create(5)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(calls.get()).isOne();
        assertThat(reviews.findAll()).singleElement().satisfies(review -> assertThat(review.getAuthorId()).isEqualTo(2L));
        assertThat(reputations.findById(5L).orElseThrow().getReviewCount()).isOne();
    }

    @ParameterizedTest
    @CsvSource({"BOOKING_NOT_COMPLETED,DRIVER", "BOOKING_CANCELLED,DRIVER",
            "NOT_PARTICIPANT,null", "PASSENGER_TO_PASSENGER,PASSENGER"})
    void bookingRefusalPreventsWrites(String reason, String targetRole) {
        decision = """
                {"eligible":false,"rideId":10,"authorRole":"PASSENGER","targetRole":%s,"reason":"%s"}
                """.formatted(targetRole.equals("null") ? "null" : "\"" + targetRole + "\"", reason);
        assertThat(create(5)).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(calls.get()).isOne();
        assertNoWrites();
    }

    @Test void selfReviewIsRejectedBeforeBooking() {
        assertThat(create(2)).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(calls.get()).isZero();
        assertNoWrites();
    }

    @Test void bookingFailurePreventsWrites() {
        assertThat(create(5)).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(calls.get()).isOne();
        assertNoWrites();
    }

    private void assertNoWrites() {
        assertThat(reviews.count()).isZero();
        assertThat(reputations.count()).isZero();
    }
}
