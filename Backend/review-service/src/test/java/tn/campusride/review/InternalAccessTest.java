package tn.campusride.review;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.campusride.review.entity.*;
import tn.campusride.review.repository.*;
import tn.campusride.review.warning.WarningJob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:internal;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "review.booking.internal-key=k1", "review.warnings.enabled=true", "review.warnings.start-ms=3600000"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalAccessTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired WarningJob warnings;
    @Autowired ReviewRepository reviews;
    @Autowired ReportRepository reports;
    @MockitoBean LoadBalancerClient balancer;

    @Test void internalReputationNeedsTheKey() throws Exception {
        mvc.perform(get("/internal/reviews/reputation/8")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/reviews/reputation/8").header("X-Internal-Key", "bad")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/reviews/reputation?ids=8,9").header("X-Internal-Key", "k1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].userId").value(8));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/api/reviews/hello")).andExpect(status().isOk());
    }

    @Test void acceptedReportWarnsTheAuthorOnceEvenAfterAnOutage() throws Exception {
        db.execute("CREATE TABLE IF NOT EXISTS review_warnings (report_id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL)");
        var review = new Review();
        review.setAuthorId(5L); review.setTargetUserId(6L); review.setRideId(1L); review.setRating(1);
        long reviewId = reviews.saveAndFlush(review).getId();
        var report = new Report();
        report.setReviewId(reviewId); report.setReporterId(6L); report.setReason("Insulte"); report.setStatus(ReportStatus.ACCEPTED);
        reports.saveAndFlush(report);

        List<String> calls = new CopyOnWriteArrayList<>();
        HttpServer user = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        user.createContext("/", exchange -> {
            calls.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("X-Internal-Key"));
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        user.start();
        try {
            warnings.send();   // User absent d'Eureka : rien n'est perdu
            assertThat(calls).isEmpty();
            when(balancer.choose("user-service")).thenReturn(new DefaultServiceInstance(
                    "u", "user-service", "127.0.0.1", user.getAddress().getPort(), false));
            warnings.send();
            warnings.send();
            assertThat(calls).containsExactly("/internal/users/5/warnings k1");
        } finally {
            user.stop(0);
        }
    }
}
