package tn.campusride.review.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

public abstract class OutboxPublisher {
    protected enum Stream {
        INVITATION("review_invitation_outbox"), REPUTATION("review_reputation_outbox"), PROFILE("review_profile_outbox");
        final String table;
        Stream(String table) { this.table = table; }
    }

    private final Stream stream;
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final JdbcTemplate db;
    private final RabbitTemplate rabbit;
    private final Clock clock;
    private final String exchange;
    private final String key;

    protected OutboxPublisher(Stream stream, JdbcTemplate db, RabbitTemplate rabbit, Clock clock, String exchange, String key) {
        this.stream = stream;
        this.db = db;
        this.rabbit = rabbit;
        this.clock = clock;
        this.exchange = exchange;
        this.key = key;
    }

    private record Pending(String id, String payload, int attempts) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean publishOne() {
        String filter = stream == Stream.INVITATION ? """
                AND EXISTS (SELECT 1 FROM review_invitations i
                    WHERE i.id=review_invitation_outbox.invitation_id AND i.status <> 'CANCELLED')
                """ : "";
        var rows = db.query("""
                SELECT event_id, payload, attempts FROM %s
                WHERE published_ms IS NULL AND next_attempt_ms <= ?
                %s
                ORDER BY next_attempt_ms, event_id LIMIT 1 FOR UPDATE
                """.formatted(stream.table, filter), (rs, n) -> new Pending(rs.getString(1), rs.getString(2), rs.getInt(3)), clock.millis());
        if (rows.isEmpty()) return false;
        var row = rows.get(0);
        var message = MessageBuilder.withBody(row.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).setMessageId(row.id())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
        // Stable messageId across retries, unique correlation for each individual attempt.
        var correlation = new CorrelationData(UUID.randomUUID().toString());
        try {
            rabbit.send(exchange, key, message, correlation);
            var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.isAck() || correlation.getReturned() != null) {
                throw new IllegalStateException("RabbitMQ rejected or returned event");
            }
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            long delay = Math.min(300000L, 2000L << Math.min(row.attempts(), 8));
            db.update("""
                    UPDATE %s SET attempts=attempts+1, next_attempt_ms=? WHERE event_id=?
                    """.formatted(stream.table), clock.millis() + delay, row.id());
            log.warn("Outbox event {} pending after attempt {} ({})", row.id(), row.attempts() + 1,
                    ex.getClass().getSimpleName());
            return false;
        }
        db.update("UPDATE %s SET published_ms=? WHERE event_id=?".formatted(stream.table), clock.millis(), row.id());
        return true;
    }
}
