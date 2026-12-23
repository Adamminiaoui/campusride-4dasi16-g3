package tn.campusride.common.events;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envoie les evenements en attente, dans l'ordre, et ne les marque publies qu'apres l'accuse de RabbitMQ.
 * SKIP LOCKED : deux instances du meme service ne prennent pas la meme ligne. Un doublon reste possible
 * (panne juste apres l'envoi) : les consommateurs sont idempotents.
 */
public class OutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private record Row(long id, String eventId, String key, String payload, String token) {}
    private final JdbcTemplate db;
    private final RabbitTemplate rabbit;
    private final TransactionTemplate tx;

    public OutboxDispatcher(JdbcTemplate db, RabbitTemplate rabbit, TransactionTemplate tx) {
        this.db = db;
        this.rabbit = rabbit;
        this.tx = tx;
    }

    @Scheduled(fixedDelayString = "${campusride.events.poll-ms:1000}", initialDelayString = "${campusride.events.start-ms:3000}")
    public void dispatch() {
        for (int i = 0; i < 50; i++) {
            if (!Boolean.TRUE.equals(tx.execute(status -> sendNext()))) return;
        }
    }

    private boolean sendNext() {
        List<Row> rows = db.query("""
                SELECT id, event_id, routing_key, payload, user_token FROM outbox_events
                WHERE published_at IS NULL ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED""",
                (rs, n) -> new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)));
        if (rows.isEmpty()) return false;
        Row row = rows.get(0);
        var builder = MessageBuilder.withBody(row.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json").setMessageId(row.eventId())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        // Propagation du jeton dans l'asynchrone ; il peut avoir expire a la lecture (voir EventHandler).
        if (row.token() != null) builder.setHeader("Authorization", "Bearer " + row.token());
        Message message = builder.build();
        try {
            var correlation = new CorrelationData(row.eventId());
            rabbit.send(EventTopology.EXCHANGE, row.key(), message, correlation);
            if (!correlation.getFuture().get(5, TimeUnit.SECONDS).ack()) throw new IllegalStateException("refuse par RabbitMQ");
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Evenement {} ({}) en attente : {}", row.eventId(), row.key(), ex.getMessage());
            return false;
        }
        // Le jeton n'est plus utile une fois le message parti : on ne le garde pas en base.
        db.update("UPDATE outbox_events SET published_at = CURRENT_TIMESTAMP, user_token = NULL WHERE id = ?", row.id());
        log.info("Evenement publie : {} {}", row.key(), row.eventId());
        return true;
    }
}
