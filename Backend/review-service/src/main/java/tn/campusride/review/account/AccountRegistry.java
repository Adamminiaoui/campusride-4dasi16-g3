package tn.campusride.review.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("c3 & !demo")
public class AccountRegistry {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public AccountRegistry(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    private record State(long version, String status) {
        boolean disabled() { return "DISABLED".equals(status); }
    }

    private State lock(long id) {
        // Serialize even the first event against concurrent reviews and bookings.
        db.update("""
                INSERT INTO review_account_state(user_id,account_version,status) VALUES (?,0,'UNKNOWN')
                ON DUPLICATE KEY UPDATE user_id=user_id
                """, id);
        return db.queryForObject("""
                SELECT account_version,status FROM review_account_state WHERE user_id=? FOR UPDATE
                """, (rs, n) -> new State(rs.getLong(1), rs.getString(2)), id);
    }

    public boolean allowInvitations(long first, long second) {
        return !lock(Math.min(first, second)).disabled() && !lock(Math.max(first, second)).disabled();
    }

    public void checkAuthor(long id, boolean forUpdate) {
        boolean disabled = forUpdate ? lock(id).disabled() : db.queryForObject(
                "SELECT COUNT(*) FROM review_account_state WHERE user_id=? AND status='DISABLED'", Integer.class, id) > 0;
        if (disabled) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Compte desactive");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void apply(AccountEvent event) {
        long id = event.userId();
        State previous = lock(id);
        var receipts = db.query("""
                SELECT user_id,account_version,status,occurred_at FROM review_account_receipts WHERE event_id=?
                """, (rs, n) -> new AccountEvent(event.eventId(), rs.getLong(1), rs.getLong(2),
                rs.getString(3), Instant.parse(rs.getString(4))), event.eventId().toString());
        if (!receipts.isEmpty()) {
            if (!receipts.get(0).equals(event)) throw new IllegalArgumentException("Conflicting account event ID");
            return;
        }
        if (event.accountVersion() == previous.version() && !previous.status().equals(event.status())) {
            throw new IllegalArgumentException("Conflicting account version");
        }
        db.update("""
                INSERT INTO review_account_receipts(event_id,user_id,account_version,status,occurred_at)
                VALUES (?,?,?,?,?)
                """, event.eventId().toString(), id, event.accountVersion(), event.status(), event.occurredAt().toString());
        if (event.accountVersion() <= previous.version()) return;
        db.update("UPDATE review_account_state SET account_version=?,status=? WHERE user_id=?",
                event.accountVersion(), event.status(), id);
        int cancelled = 0;
        if ("DISABLED".equals(event.status())) {
            cancelled = db.update("""
                    UPDATE review_invitations SET status='CANCELLED'
                    WHERE status='PENDING' AND (author_id=? OR target_user_id=?)
                    """, id, id);
        }
        UUID messageId = UUID.randomUUID();
        Instant now = Instant.now();
        var payload = json.createObjectNode().put("type", "ReviewProfileUpdated").put("version", 1)
                .put("eventId", messageId.toString()).put("sourceEventId", event.eventId().toString())
                .put("userId", id).put("accountVersion", event.accountVersion()).put("status", event.status())
                .put("cancelledInvitations", cancelled).put("occurredAt", now.toString());
        db.update("""
                INSERT INTO review_profile_outbox(event_id,user_id,account_version,payload,next_attempt_ms)
                VALUES (?,?,?,?,?)
                """, messageId.toString(), id, event.accountVersion(), payload.toString(), now.toEpochMilli());
    }
}
