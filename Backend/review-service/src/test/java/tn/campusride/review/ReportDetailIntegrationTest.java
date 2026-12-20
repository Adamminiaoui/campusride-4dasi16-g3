package tn.campusride.review;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.campusride.review.entity.*;
import tn.campusride.review.repository.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"USER_URL=", "spring.datasource.url=jdbc:h2:mem:a2;MODE=MySQL;DB_CLOSE_DELAY=-1"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(ReviewApplicationTest.TestJwtConfig.class)
class ReportDetailIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @Autowired ReportRepository reports;
    @Autowired ReviewRepository reviews;
    @MockitoBean LoadBalancerClient balancer;
    private HttpServer user;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private volatile int reporterStatus = 200;
    private Long reviewId;

    @BeforeEach void setup() throws Exception {
        reports.deleteAll();
        reviews.deleteAll();
        reviewId = review(2, 10);
        user = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        user.createContext("/internal/users/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().toString();
                calls.add(exchange.getRequestMethod() + " " + path);
                if (exchange.getRequestHeaders().containsKey("Authorization")) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                boolean author = path.equals("/internal/users/2");
                if (!author && reporterStatus != 200) {
                    exchange.sendResponseHeaders(reporterStatus, -1);
                    return;
                }
                byte[] body = """
                        {"id":%d,"firstName":"Test","lastName":"User","status":"%s","roles":["DRIVER"],"universityId":1}
                        """.formatted(author ? 2 : 3, author ? "DISABLED" : "ACTIVE").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        user.start();
        when(balancer.choose("user-service")).thenReturn(new DefaultServiceInstance(
                "test", "user-service", "127.0.0.1", user.getAddress().getPort(), false));
    }

    @AfterEach void stop() { user.stop(0); }

    private Long review(long author, long ride) {
        var review = new Review();
        review.setAuthorId(author);
        review.setRideId(ride);
        review.setRating(3);
        review.setTargetUserId(5L);
        review.setComment("Avis A2");
        return reviews.saveAndFlush(review).getId();
    }

    private Long report(Long review, long reporter, ReportStatus status) {
        var report = new Report();
        report.setReviewId(review);
        report.setReporterId(reporter);
        report.setReason("Insulte");
        report.setStatus(status);
        return reports.saveAndFlush(report).getId();
    }

    private ResultActions request(long id, String role) throws Exception {
        var claims = JwtClaimsSet.builder().issuer("https://issuer.test").audience(List.of("review-test"))
                .subject("9").claim("roles", List.of(role)).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300)).build();
        String token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return mvc.perform(get("/api/admin/reports/{id}", id).header("Authorization", "Bearer " + token));
    }

    @Test void adminGetsBothAccountsAndEarlierReportsForThisAuthorOnly() throws Exception {
        report(review(7, 12), 4, ReportStatus.ACCEPTED);
        Long first = report(review(2, 11), 4, ReportStatus.ACCEPTED);
        report(reviewId, 6, ReportStatus.DISMISSED);
        report(reviewId, 7, ReportStatus.OPEN);
        Long current = report(reviewId, 3, ReportStatus.OPEN);
        report(reviewId, 8, ReportStatus.ACCEPTED);
        request(current, "ADMIN").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.review.comment").value("Avis A2"))
                .andExpect(jsonPath("$.author.status").value("DISABLED"))
                .andExpect(jsonPath("$.reporter.status").value("ACTIVE"))
                .andExpect(jsonPath("$.reporter.firstName").value("Test"))
                .andExpect(jsonPath("$.history.length()").value(3))
                .andExpect(jsonPath("$.history[2].id").value(first))
                .andExpect(jsonPath("$.confirmedCount").value(1))
                .andExpect(jsonPath("$.priority").value("HIGH"));
        assertThat(calls).containsExactly("GET /internal/users/2", "GET /internal/users/3");
    }

    @Test void rejectsUnauthorizedRequestsBeforeLookup() throws Exception {
        mvc.perform(get("/api/admin/reports/1")).andExpect(status().isUnauthorized());
        request(1, "PASSENGER").andExpect(status().isForbidden());
        request(0, "ADMIN").andExpect(status().isBadRequest());
        request(9999, "ADMIN").andExpect(status().isNotFound());
        verifyNoInteractions(balancer);
    }

    @Test void missingReporterKeepsTheCaseReadable() throws Exception {
        reporterStatus = 404;
        request(report(reviewId, 3, ReportStatus.OPEN), "ADMIN").andExpect(status().isOk())
                .andExpect(jsonPath("$.reporter.id").value(3))
                .andExpect(jsonPath("$.reporter.found").value(false))
                .andExpect(jsonPath("$.author.found").value(true));
    }

    @ParameterizedTest @ValueSource(ints = {401, 500, 503})
    void upstreamFailureDoesNotChangeReport(int code) throws Exception {
        reporterStatus = code;
        Long id = report(reviewId, 3, ReportStatus.OPEN);
        request(id, "ADMIN").andExpect(status().isServiceUnavailable());
        assertThat(reports.findById(id).orElseThrow().getStatus()).isEqualTo(ReportStatus.OPEN);
    }

    @Test void wrongAccountIdIsRejected() throws Exception {
        request(report(reviewId, 42, ReportStatus.OPEN), "ADMIN").andExpect(status().isServiceUnavailable());
    }

    @Test void noInstanceIsUnavailable() throws Exception {
        when(balancer.choose("user-service")).thenReturn(null);
        request(report(reviewId, 3, ReportStatus.OPEN), "ADMIN").andExpect(status().isServiceUnavailable());
    }

    @Test void sameUserIsFetchedOnceAndCurrentDecisionExcluded() throws Exception {
        request(report(reviewId, 2, ReportStatus.ACCEPTED), "ADMIN").andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedCount").value(0))
                .andExpect(jsonPath("$.priority").value("MEDIUM"));
        assertThat(calls).hasSize(1);
    }
}
