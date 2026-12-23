package tn.campusride.review.reputation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.springframework.amqp.core.Message;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.campusride.review.reputation.ReputationOutbox.ReputationUpdated;

// Test partner only. Store the latest complete snapshot and its version atomically.
final class TestReputationConsumer {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final String name;

    TestReputationConsumer(JdbcTemplate db, ObjectMapper json, String name) {
        this.db = db;
        this.json = json;
        this.name = name;
    }

    boolean accept(Message message) throws IOException {
        var e = json.readValue(message.getBody(), ReputationUpdated.class);
        if (!"ReputationUpdated".equals(e.type()) || e.version() != 1 || e.reputationVersion() < 1
                || !e.eventId().toString().equals(message.getMessageProperties().getMessageId())) {
            throw new IllegalArgumentException("Unsupported event");
        }
        db.update("""
                INSERT INTO test_reputation_projection (subscriber,user_id,last_version) VALUES (?,?,0)
                ON DUPLICATE KEY UPDATE user_id=user_id
                """, name, e.userId());
        return db.update("""
                UPDATE test_reputation_projection SET last_version=?,event_id=?,average_rating=?,review_count=?
                WHERE subscriber=? AND user_id=? AND last_version < ?
                """, e.reputationVersion(), e.eventId().toString(), e.newAverage(), e.reviewCount(),
                name, e.userId(), e.reputationVersion()) == 1;
    }
}
