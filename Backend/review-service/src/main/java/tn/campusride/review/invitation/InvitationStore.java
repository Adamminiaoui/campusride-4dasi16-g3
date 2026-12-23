package tn.campusride.review.invitation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import tn.campusride.review.account.AccountRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.review.repository.ReviewRepository;
import tn.campusride.review.service.impl.ReviewServiceImpl.ReviewCreated;

public class InvitationStore {
    enum Status { PENDING, COMPLETED, EXPIRED, CANCELLED }

    record ReviewInvitationCreated(String type, int version, UUID eventId, UUID invitationId,
            long bookingId, long rideId, long authorId, long targetUserId, String createdAt, String expiresAt) {}

    private final JdbcTemplate db;
    private final ReviewRepository reviews;
    private final ObjectMapper json;
    private final Clock clock;
    private final AccountRegistry accounts;

    public InvitationStore(JdbcTemplate db, ReviewRepository reviews, ObjectMapper json, Clock clock,
                           AccountRegistry accounts) {
        this.accounts = accounts;
        this.db = db;
        this.reviews = reviews;
        this.json = json;
        this.clock = clock;
    }

    public boolean processed(BookingCompleted event) {
        var rows = db.query("""
                SELECT booking_id, ride_id, driver_id, passenger_id, completed_ms
                FROM review_booking_receipts WHERE event_id = ? OR booking_id = ?
                """, (rs, n) -> rs.getLong(1) == event.bookingId() && rs.getLong(2) == event.rideId()
                && rs.getLong(3) == event.driverId() && rs.getLong(4) == event.passengerId()
                && rs.getLong(5) == event.completedAt().toEpochMilli(), event.eventId().toString(), event.bookingId());
        if (rows.contains(false)) throw new IllegalArgumentException("Conflicting BookingCompleted");
        return !rows.isEmpty();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void register(BookingCompleted event) {
        if (processed(event)) return;
        // Unique keys arbitrate concurrent deliveries. A losing transaction is retried as a whole.
        db.update("""
                INSERT INTO review_booking_receipts
                (event_id, booking_id, ride_id, driver_id, passenger_id, completed_ms) VALUES (?,?,?,?,?,?)
                """, event.eventId().toString(), event.bookingId(), event.rideId(), event.driverId(),
                event.passengerId(), event.completedAt().toEpochMilli());
        if (accounts != null && !accounts.allowInvitations(event.driverId(), event.passengerId())) return;
        Instant now = clock.instant();
        Instant deadline = event.completedAt().plus(Duration.ofDays(7));
        invite(event, event.driverId(), event.passengerId(), now, deadline);
        invite(event, event.passengerId(), event.driverId(), now, deadline);
    }

    private void invite(BookingCompleted event, long author, long target, Instant now, Instant deadline) {
        if (db.queryForObject("""
                SELECT COUNT(*) FROM review_invitations WHERE ride_id=? AND author_id=? AND target_user_id=?
                """, Integer.class, event.rideId(), author, target) > 0) return;
        Status status = reviews.existsByRideIdAndAuthorIdAndTargetUserId(event.rideId(), author, target)
                ? Status.COMPLETED : now.isBefore(deadline) ? Status.PENDING : Status.EXPIRED;
        UUID id = UUID.randomUUID();
        db.update("""
                INSERT INTO review_invitations
                (id,booking_id,ride_id,author_id,target_user_id,status,created_ms,expires_ms)
                VALUES (?,?,?,?,?,?,?,?)
                """, id.toString(), event.bookingId(), event.rideId(), author, target, status.name(),
                now.toEpochMilli(), deadline.toEpochMilli());
        if (status != Status.PENDING) return;
        UUID messageId = UUID.randomUUID();
        var message = new ReviewInvitationCreated("ReviewInvitationCreated", 1, messageId, id,
                event.bookingId(), event.rideId(), author, target, now.toString(), deadline.toString());
        try {
            db.update("""
                    INSERT INTO review_invitation_outbox (event_id, invitation_id, payload, next_attempt_ms)
                    VALUES (?,?,?,?)
                    """, messageId.toString(), id.toString(), json.writeValueAsString(message), now.toEpochMilli());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize invitation", ex);
        }
    }

    @EventListener
    public void reviewed(ReviewCreated review) {
        db.update("""
                UPDATE review_invitations SET status=CASE WHEN expires_ms > ? THEN 'COMPLETED' ELSE 'EXPIRED' END
                WHERE ride_id=? AND author_id=? AND target_user_id=? AND status='PENDING'
                """, clock.millis(), review.rideId(), review.authorId(), review.targetId());
    }

    @Transactional
    public void reconcile() {
        // Also covers reviews committed concurrently with invitation creation.
        db.update("""
                UPDATE review_invitations SET status='COMPLETED' WHERE status='PENDING' AND EXISTS (
                  SELECT 1 FROM reviews r WHERE r.ride_id=review_invitations.ride_id
                    AND r.author_id=review_invitations.author_id AND r.target_user_id=review_invitations.target_user_id)
                """);
        db.update("UPDATE review_invitations SET status='EXPIRED' WHERE status='PENDING' AND expires_ms<=?",
                clock.millis());
    }
}
