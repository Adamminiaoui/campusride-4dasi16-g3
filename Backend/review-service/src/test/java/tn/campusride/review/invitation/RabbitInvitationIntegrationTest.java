package tn.campusride.review.invitation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import tn.campusride.review.client.BookingClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static tn.campusride.review.invitation.C1TestProducer.*;

@EnabledIfEnvironmentVariable(named = "C1_TEST_PORT", matches = "[0-9]+")
@ActiveProfiles({"test", "c1"})
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:c1rabbit;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.rabbitmq.addresses=127.0.0.1:${C1_TEST_PORT}",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.rabbitmq.listener.simple.retry.initial-interval=100ms",
        "review.c1.start-ms=3600000"
})
@Sql("/db/migration/V001__review_invitations.sql")
class RabbitInvitationIntegrationTest {
    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired RabbitListenerEndpointRegistry registry;
    @Autowired InvitationPublisher publisher;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @MockitoBean BookingClient booking;

    @Test void realBrokerRetriesConfirmsDeduplicatesAndDeadLetters() throws Exception {
        when(booking.isEligible(10L, 11L, 22L))
                .thenThrow(new IllegalStateException("Simulated transient Booking failure")).thenReturn(true);
        registry.start();
        try {
            var completed = event(100, 10, Instant.now().minusSeconds(1));
            send(rabbit, completed);
            send(rabbit, completed);
            send(rabbit, "{invalid");
            Message rejected = rabbit.receive(InvitationConfiguration.DEAD, 15000);
            assertThat(rejected).isNotNull();
            assertThat(rejected.getBody()).isEqualTo(message("{invalid").getBody());
            verify(booking, times(2)).isEligible(10L, 11L, 22L);
            assertThat(count("review_invitations")).isEqualTo(2);
            assertThat(count("review_invitation_outbox")).isEqualTo(2);

            // No outgoing binding yet. An exchange ACK alone must not mark the event sent.
            assertThat(publisher.publishOne()).isFalse();
            assertThat(count("review_invitation_outbox WHERE attempts=1 AND published_ms IS NULL")).isOne();
            // Timed receives cancel their consumer after each delivery. Keep the queue until disconnect.
            var output = new Queue("c1.test." + java.util.UUID.randomUUID(), false, true, false);
            admin.declareQueue(output);
            admin.declareBinding(BindingBuilder.bind(output).to(new TopicExchange("campusride.events"))
                    .with("review.invitation.created.v1"));
            assertThat(publisher.publishOne()).isTrue();
            await().atMost(10, TimeUnit.SECONDS).until(publisher::publishOne);
            var ids = new HashSet<String>();
            var authors = new HashSet<Long>();
            for (int i = 0; i < 2; i++) {
                Message received = rabbit.receive(output.getName(), 5000);
                assertThat(received).isNotNull();
                var body = json.readTree(received.getBody());
                assertThat(body.path("type").asText()).isEqualTo("ReviewInvitationCreated");
                assertThat(body.path("eventId").asText()).isEqualTo(received.getMessageProperties().getMessageId());
                ids.add(body.path("eventId").asText());
                authors.add(body.path("authorId").asLong());
                assertThat(body.path("authorId").asLong() + body.path("targetUserId").asLong()).isEqualTo(33);
            }
            assertThat(ids).hasSize(2);
            assertThat(authors).containsExactlyInAnyOrder(11L, 22L);
            assertThat(count("review_invitation_outbox WHERE published_ms IS NOT NULL")).isEqualTo(2);
            assertThat(publisher.publishOne()).isFalse();
            assertThat(rabbit.receive(output.getName(), 200)).isNull();
        } finally {
            registry.stop();
        }
    }

    private int count(String table) {
        return db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
