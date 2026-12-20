package tn.campusride.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.review.account.AccountConfiguration;
import tn.campusride.review.account.ProfilePublisher;
import tn.campusride.review.client.BookingClient;
import tn.campusride.review.dto.*;
import tn.campusride.review.invitation.*;
import tn.campusride.review.repository.*;
import tn.campusride.review.service.ReportService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "C3_TEST_PORT", matches = "[0-9]+")
@ActiveProfiles({"test", "c1", "c2", "c3"})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.rabbitmq.listener.simple.retry.initial-interval=100ms",
        "review.security.user-id-claim=sub",
        "review.c1.start-ms=3600000", "review.c2.start-ms=3600000", "review.c3.start-ms=3600000"
})
@Import(ReviewApplicationTest.TestJwtConfig.class)
@Sql({"/db/migration/V001__review_invitations.sql", "/db/migration/V002__review_reputation_outbox.sql",
        "/db/migration/V003__review_account_state.sql"})
class RabbitAccountIntegrationTest {
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry props) {
        int port = Integer.parseInt(System.getenv("C3_DB_PORT"));
        props.add("spring.datasource.url", () -> "jdbc:mariadb://127.0.0.1:" + port + "/c3_test");
        props.add("spring.datasource.driver-class-name", () -> "org.mariadb.jdbc.Driver");
        props.add("spring.datasource.username", () -> "c3_test");
        props.add("spring.datasource.password", () -> System.getenv("C3_TEST_PASSWORD"));
        props.add("spring.rabbitmq.addresses", () -> "127.0.0.1:" + Integer.parseInt(System.getenv("C3_TEST_PORT")));
    }

    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired RabbitListenerEndpointRegistry registry;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired InvitationStore invitations;
    @Autowired InvitationPublisher invitationPublisher;
    @Autowired ProfilePublisher profiles;
    @Autowired AccountConfiguration consumer;
    @Autowired TransactionTemplate transaction;
    @Autowired JwtEncoder encoder;
    @Autowired TestRestTemplate http;
    @Autowired ReportService reports;
    @Autowired ReviewRepository reviews;
    @Autowired ReputationRepository reputations;
    @Autowired ReportRepository reportRepository;
    @MockitoBean BookingClient booking;

    private BookingCompleted completed(long ride, long daysAgo) {
        return new BookingCompleted(UUID.randomUUID(), ride, ride, 2, 5, Instant.now().minusSeconds(daysAgo * 86400));
    }

    // C3 test producer only. User Service does not yet publish these messages.
    private Message event(long version, boolean disabled) throws Exception {
        var body = json.createObjectNode().put("version", 1).put("eventId", UUID.randomUUID().toString())
                .put("userId", 2).put("accountVersion", version).put("occurredAt", Instant.now().toString())
                .put("type", disabled ? "UserDisabled" : "UserReactivated")
                .put("status", disabled ? "DISABLED" : "ACTIVE");
        return MessageBuilder.withBody(json.writeValueAsBytes(body)).setContentType("application/json").build();
    }

    private void send(String key, Message message) {
        rabbit.send("campusride.events", key, message);
    }

    private int count(String expression) {
        return db.queryForObject("SELECT COUNT(*) FROM " + expression, Integer.class);
    }

    private HttpStatusCode post(long ride, HttpHeaders headers) {
        var request = new CreateReviewRequest(ride, 5L, 4, "Avis C3");
        return http.postForEntity("/api/reviews", new HttpEntity<>(request, headers), String.class).getStatusCode();
    }

    @Test void accountLifecycleOnRealRabbitAndMariaDb() throws Exception {
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("c3_test");
        when(booking.isEligible(anyLong(), anyLong(), anyLong())).thenReturn(true);
        var claims = JwtClaimsSet.builder().issuer("https://issuer.test").audience(List.of("review-test"))
                .subject("2").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        var headers = new HttpHeaders();
        headers.setBearerAuth(encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue());
        assertThat(post(10, headers)).isEqualTo(HttpStatus.CREATED);
        var review = reviews.findAll().get(0);
        var report = reports.createReport(review.getId(), 5L, new CreateReportRequest("Test C3"));
        invitations.register(completed(10, 0));
        invitations.register(completed(11, 0));
        invitations.register(completed(12, 8));
        assertThat(count("review_invitations WHERE status='PENDING'")).isEqualTo(3);

        var rollback = event(1, true);
        rollback.getMessageProperties().setReceivedRoutingKey("user.disabled.v1");
        transaction.executeWithoutResult(tx -> {
            try {
                consumer.receive(rollback);
            } catch (java.io.IOException ex) {
                throw new AssertionError(ex);
            }
            assertThat(count("review_profile_outbox")).isOne();
            assertThat(count("review_invitations WHERE status='CANCELLED'")).isEqualTo(3);
            tx.setRollbackOnly();
        });
        assertThat(count("review_profile_outbox")).isZero();
        assertThat(count("review_account_receipts")).isZero();
        assertThat(count("review_account_state WHERE status='DISABLED'")).isZero();
        assertThat(count("review_invitations WHERE status='PENDING'")).isEqualTo(3);

        var listener = registry.getListenerContainer("review-account-events");
        listener.start();
        try {
            var disabled = event(2, true);
            when(booking.isEligible(15L, 2L, 5L)).thenAnswer(call -> {
                send("user.disabled.v1", disabled);
                await().atMost(10, TimeUnit.SECONDS).until(() ->
                        count("review_account_state WHERE status='DISABLED'") == 1);
                return true;
            });
            assertThat(post(15, headers)).isEqualTo(HttpStatus.FORBIDDEN);
            verify(booking).isEligible(15L, 2L, 5L);
            assertThat(reviews.count()).isOne();
            send("user.disabled.v1", disabled);
            send("user.reactivated.v1", event(1, false));
            send("user.reactivated.v1", event(2, false));
            var rejected = rabbit.receive("review.user.status.v1.dlq", 15000);
            assertThat(rejected).isNotNull();
            assertThat(json.readTree(rejected.getBody()).path("accountVersion").asLong()).isEqualTo(2);
            // Confirms may use different channels. A DLQ delivery is not a barrier for other messages.
            await().atMost(10, TimeUnit.SECONDS).until(() -> count("review_account_receipts") == 2);
            assertThat(count("review_profile_outbox")).isOne();
            assertThat(count("review_invitations WHERE status='CANCELLED'")).isEqualTo(3);
            assertThat(count("review_invitations WHERE status='EXPIRED'")).isEqualTo(2);
            assertThat(count("review_invitations WHERE status='COMPLETED'")).isOne();
            assertThat(invitationPublisher.publishOne()).isFalse();
            assertThat(count("review_invitation_outbox WHERE attempts>0")).isZero();
            assertThat(post(13, headers)).isEqualTo(HttpStatus.FORBIDDEN);
            verify(booking, never()).isEligible(13L, 2L, 5L);
            var blocked = completed(13, 0);
            invitations.register(blocked);
            assertThat(count("review_invitations WHERE ride_id=13")).isZero();
            assertThat(reviews.existsById(review.getId())).isTrue();
            assertThat(reportRepository.existsById(report.getId())).isTrue();
            assertThat(reputations.findById(5L).orElseThrow().getAverageRating()).isEqualByComparingTo("4.00");
            assertThat(count("review_reputation_outbox")).isOne();

            assertThat(profiles.publishOne()).isFalse();
            assertThat(count("review_profile_outbox WHERE attempts=1 AND published_ms IS NULL")).isOne();
            var output = new Queue("c3.test." + UUID.randomUUID(), false, true, false);
            admin.declareQueue(output);
            admin.declareBinding(BindingBuilder.bind(output).to(new TopicExchange("campusride.events"))
                    .with("review.profile.updated.v1"));
            await().atMost(10, TimeUnit.SECONDS).until(profiles::publishOne);
            var response = rabbit.receive(output.getName(), 5000);
            assertThat(response).isNotNull();
            var profile = json.readTree(response.getBody());
            assertThat(profile.path("type").asText()).isEqualTo("ReviewProfileUpdated");
            assertThat(profile.path("eventId").asText()).isEqualTo(response.getMessageProperties().getMessageId());
            assertThat(profile.path("status").asText()).isEqualTo("DISABLED");
            assertThat(profile.path("cancelledInvitations").asInt()).isEqualTo(3);

            send("user.reactivated.v1", event(4, false));
            await().atMost(10, TimeUnit.SECONDS).until(() ->
                    count("review_account_state WHERE status='ACTIVE' AND account_version=4") == 1);
            send("user.disabled.v1", event(3, true));
            send("user.disabled.v1", event(5, false));
            assertThat(rabbit.receive("review.user.status.v1.dlq", 15000)).isNotNull();
            await().atMost(10, TimeUnit.SECONDS).until(() -> count("review_account_receipts") == 4);
            assertThat(count("review_account_state WHERE status='ACTIVE' AND account_version=4")).isOne();
            assertThat(profiles.publishOne()).isTrue();
            assertThat(json.readTree(rabbit.receive(output.getName(), 5000).getBody()).path("status").asText())
                    .isEqualTo("ACTIVE");
            assertThat(count("review_profile_outbox WHERE published_ms IS NOT NULL")).isEqualTo(2);
            invitations.register(blocked);
            assertThat(count("review_invitations WHERE ride_id=13")).isZero();
            invitations.register(completed(14, 0));
            assertThat(count("review_invitations WHERE status='PENDING'")).isEqualTo(2);
            assertThat(count("review_invitations WHERE status='CANCELLED'")).isEqualTo(3);
            assertThat(post(14, headers)).isEqualTo(HttpStatus.CREATED);
        } finally {
            listener.stop();
        }
    }
}
