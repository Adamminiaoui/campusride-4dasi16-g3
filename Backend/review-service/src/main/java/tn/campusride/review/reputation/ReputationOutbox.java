package tn.campusride.review.reputation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("c2 & !demo")
public class ReputationOutbox {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public ReputationOutbox(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    public record ReputationUpdated(String type, int version, UUID eventId, long userId,
            BigDecimal oldAverage, BigDecimal newAverage, int oldReviewCount, int reviewCount,
            ReputationChange.Reason reason, String occurredAt, long reputationVersion) {}

    // Synchronous listener: the caller still holds the per-user reputation lock.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(ReputationChange change) {
        db.update("""
                INSERT INTO review_reputation_versions (user_id, reputation_version) VALUES (?, 1)
                ON DUPLICATE KEY UPDATE reputation_version = reputation_version + 1
                """, change.userId());
        long version = db.queryForObject("""
                SELECT reputation_version FROM review_reputation_versions WHERE user_id=?
                """, Long.class, change.userId());
        var now = Instant.now();
        var event = new ReputationUpdated("ReputationUpdated", 1, UUID.randomUUID(), change.userId(),
                change.oldAverage(), change.newAverage(), change.oldReviewCount(), change.reviewCount(),
                change.reason(), now.toString(), version);
        try {
            db.update("""
                    INSERT INTO review_reputation_outbox
                    (event_id, user_id, reputation_version, payload, next_attempt_ms) VALUES (?,?,?,?,?)
                    """, event.eventId().toString(), event.userId(), version,
                    json.writeValueAsString(event), now.toEpochMilli());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize ReputationUpdated", ex);
        }
    }
}
