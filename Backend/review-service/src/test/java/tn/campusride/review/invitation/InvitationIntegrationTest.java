package tn.campusride.review.invitation;

import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.review.client.BookingClient;
import tn.campusride.review.dto.CreateReviewRequest;
import tn.campusride.review.service.ReviewService;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static tn.campusride.review.invitation.C1TestProducer.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:c1;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.rabbitmq.listener.simple.auto-startup=false", "review.c1.start-ms=3600000"})
@ActiveProfiles({"test","c1"})
@Sql("/db/migration/V001__review_invitations.sql")
class InvitationIntegrationTest {
    @Autowired InternalInvitationController internal;
    @Autowired InvitationConsumer consumer;
    @Autowired InvitationStore store;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired ReviewService reviews;
    @MockitoBean BookingClient booking;
    @MockitoBean Clock clock;
    private final Instant now = Instant.parse("2026-03-01T00:00:00Z");

    @BeforeEach void reset() {
        db.update("DELETE FROM review_invitation_outbox");
        db.update("DELETE FROM review_invitations");
        db.update("DELETE FROM review_booking_receipts");
        db.update("DELETE FROM reviews");
        db.update("DELETE FROM reputations");
        when(clock.instant()).thenReturn(now);
        when(clock.millis()).thenReturn(now.toEpochMilli());
        when(booking.isEligible(anyLong(), anyLong(), anyLong())).thenReturn(true);
    }

    private int count(String table) {
        return db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    @Test void duplicateDeliveriesAndAnotherBookingForSamePairDoNotReinvite() throws Exception {
        var original = message(event(1, 10, now));
        consumer.consume(original);
        consumer.consume(original);
        consumer.consume(message(event(1, 10, now)));
        consumer.consume(message(event(2, 10, now)));
        assertThat(count("review_invitations")).isEqualTo(2);
        assertThat(count("review_invitation_outbox")).isEqualTo(2);
        assertThat(db.queryForList("SELECT author_id FROM review_invitations", Long.class))
                .containsExactlyInAnyOrder(11L, 22L);
        assertThat(db.queryForList("SELECT expires_ms FROM review_invitations", Long.class))
                .containsOnly(now.plus(Duration.ofDays(7)).toEpochMilli());
        assertThatThrownBy(() -> consumer.consume(message(event(1, 99, now))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void rollbackLeavesNoReceiptInvitationOrEvent() {
        tx.executeWithoutResult(transaction -> {
            try { consumer.consume(message(event(1, 10, now))); }
            catch (Exception ex) { throw new AssertionError(ex); }
            assertThat(count("review_invitation_outbox")).isEqualTo(2);
            transaction.setRollbackOnly();
        });
        assertThat(count("review_booking_receipts")).isZero();
        assertThat(count("review_invitations")).isZero();
        assertThat(count("review_invitation_outbox")).isZero();
    }

    @Test void refusesIneligibleBooking() {
        when(booking.isEligible(10L, 11L, 22L)).thenReturn(false);
        assertThatThrownBy(() -> consumer.consume(message(event(1, 10, now))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(count("review_booking_receipts")).isZero();
    }

    @Test void reviewAndExpirationAffectOnlyTheCorrectDirection() throws Exception {
        consumer.consume(message(event(1, 10, now)));
        reviews.createReview(11L, new CreateReviewRequest(10L, 22L, 5, "C1"));
        assertThat(count("review_invitations WHERE author_id=11 AND status='COMPLETED'")).isOne();
        assertThat(count("review_invitations WHERE author_id=22 AND status='PENDING'")).isOne();
        assertThat(internal.open(11L)).isEmpty();
        assertThat(internal.open(22L)).hasSize(1);
        when(clock.millis()).thenReturn(now.plus(Duration.ofDays(7)).toEpochMilli());
        store.reconcile();
        assertThat(count("review_invitations WHERE status='EXPIRED'")).isOne();
        assertThat(count("review_invitations WHERE status='COMPLETED'")).isOne();
    }

    @Test void delayedEventDoesNotNotifyExpiredOrAlreadyReviewedPairs() throws Exception {
        reviews.createReview(22L, new CreateReviewRequest(10L, 11L, 4, "Avant"));
        consumer.consume(message(event(1, 10, now)));
        consumer.consume(message(event(2, 20, now.minus(Duration.ofDays(7)))));
        assertThat(count("review_invitations WHERE status='COMPLETED'")).isOne();
        assertThat(count("review_invitations WHERE status='EXPIRED'")).isEqualTo(2);
        assertThat(count("review_invitation_outbox")).isOne();
    }

    @Test void concurrentDeliveriesConvergeAfterRetry() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        var input = message(event(1, 10, now));
        Callable<Void> task = () -> {
            start.await(5, TimeUnit.SECONDS);
            try { consumer.consume(input); }
            catch (org.springframework.dao.DataAccessException conflict) { consumer.consume(input); }
            return null;
        };
        try {
            var first = pool.submit(task);
            var second = pool.submit(task);
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
            assertThat(count("review_booking_receipts")).isOne();
            assertThat(count("review_invitations")).isEqualTo(2);
            assertThat(count("review_invitation_outbox")).isEqualTo(2);
        } finally { pool.shutdownNow(); }
    }
}
