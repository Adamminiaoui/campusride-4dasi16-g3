package tn.campusride.review.reputation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.review.client.BookingClient;
import tn.campusride.review.dto.*;
import tn.campusride.review.service.ReviewService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "C2_TEST_PORT", matches = "[0-9]+")
@ActiveProfiles({"test","c1","c2"})
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:c2rabbit;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.rabbitmq.addresses=127.0.0.1:${C2_TEST_PORT}",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "review.c1.start-ms=3600000", "review.c2.start-ms=3600000"
})
@Sql({"/db/migration/V001__review_invitations.sql", "/db/migration/V002__review_reputation_outbox.sql"})
class RabbitReputationIntegrationTest {
    private static final String EXCHANGE = "campusride.events";
    private static final String KEY = "review.reputation.updated.v1";
    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired ReputationPublisher publisher;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper json;
    @Autowired ReviewService reviews;
    @MockitoBean BookingClient booking;

    private String subscribe() {
        var queue = new Queue("test.c2." + UUID.randomUUID(), false, true, false);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(new TopicExchange(EXCHANGE)).with(KEY));
        return queue.getName();
    }

    private Message receive(String queue) {
        Message message = rabbit.receive(queue, 5000);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(KEY);
        return message;
    }

    @Test void offlineThenReplayOutOfOrderAndDuplicateAcrossTwoSubscribers() throws Exception {
        db.execute("""
                CREATE TABLE test_reputation_projection (
                    subscriber VARCHAR(32), user_id BIGINT, last_version BIGINT, event_id CHAR(36),
                    average_rating DECIMAL(3,2), review_count INT, PRIMARY KEY(subscriber,user_id))
                """);
        when(booking.isEligible(10L, 2L, 5L)).thenReturn(true);
        var id = reviews.createReview(2L, new CreateReviewRequest(10L, 5L, 3, "C2")).getId();
        String original = db.queryForObject("SELECT event_id FROM review_reputation_outbox", String.class);

        // An unreachable loopback endpoint exercises the same SQL retry path without stopping C1.
        var offline = new CachingConnectionFactory("127.0.0.1", 0);
        try {
            var failed = new ReputationPublisher(db, new RabbitTemplate(offline), EXCHANGE, KEY);
            tx.executeWithoutResult(s -> assertThat(failed.publishOne()).isFalse());
        } finally {
            offline.destroy();
        }
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM review_reputation_outbox
                WHERE attempts=1 AND published_ms IS NULL AND next_attempt_ms>0
                """, Integer.class)).isOne();
        db.update("UPDATE review_reputation_outbox SET next_attempt_ms=? WHERE reputation_version=1",
                System.currentTimeMillis() + 60000);
        String queueA = subscribe();
        String queueB = subscribe();
        var a = new TestReputationConsumer(db, json, "subscriber-A");
        var b = new TestReputationConsumer(db, json, "subscriber-B");

        reviews.updateReview(id, 2L, new UpdateReviewRequest(5, "Correction"));
        // Simulate a crash after the broker ACK but before the local commit.
        tx.executeWithoutResult(s -> {
            assertThat(publisher.publishOne()).isTrue();
            s.setRollbackOnly();
        });
        Message latest = receive(queueA);
        assertThat(a.accept(latest)).isTrue();
        assertThat(publisher.publishOne()).isTrue();
        Message duplicate = receive(queueA);
        assertThat(duplicate.getBody()).isEqualTo(latest.getBody());
        assertThat(new TestReputationConsumer(db, json, "subscriber-A").accept(duplicate)).isFalse();

        db.update("UPDATE review_reputation_outbox SET next_attempt_ms=0 WHERE reputation_version=1");
        assertThat(publisher.publishOne()).isTrue();
        Message old = receive(queueA);
        assertThat(old.getMessageProperties().getMessageId()).isEqualTo(original);
        assertThat(a.accept(old)).isFalse();
        Message newestB = receive(queueB);
        Message replayB = receive(queueB);
        assertThat(b.accept(receive(queueB))).isTrue();
        assertThat(b.accept(newestB)).isTrue();
        assertThat(b.accept(replayB)).isFalse();
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM test_reputation_projection WHERE user_id=5 AND last_version=2
                AND average_rating=5 AND review_count=1
                """, Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM review_reputation_outbox WHERE published_ms IS NOT NULL",
                Integer.class)).isEqualTo(2);
        assertThat(publisher.publishOne()).isFalse();
    }
}
