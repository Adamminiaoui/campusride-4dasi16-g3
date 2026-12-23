package tn.userservice.events;

import java.time.Instant;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tn.campusride.common.events.EventHandler;
import tn.campusride.common.events.EventTopology;
import tn.userservice.entity.PendingReview;
import tn.userservice.entity.UserReputation;
import tn.userservice.repository.PendingReviewRepository;
import tn.userservice.repository.UserReputationRepository;

/** U-A3 : reputation recalculee par Review, et invitations a laisser un avis. */
@Component
public class ReviewEventsListener {
    static final String REPUTATION = "user.review.reputation.updated.v1";
    static final String INVITATION = "user.review.invitation.created.v1";

    @Configuration
    static class Topology {
        @Bean Declarables reputationQueue() { return EventTopology.queue(REPUTATION, "review.reputation.updated.v1"); }
        @Bean Declarables invitationQueue() { return EventTopology.queue(INVITATION, "review.invitation.created.v1"); }
    }

    private final EventHandler events;
    private final UserReputationRepository reputations;
    private final PendingReviewRepository pending;

    public ReviewEventsListener(EventHandler events, UserReputationRepository reputations, PendingReviewRepository pending) {
        this.events = events;
        this.reputations = reputations;
        this.pending = pending;
    }

    @RabbitListener(queues = REPUTATION)
    public void reputation(Message message) {
        events.handle(message, "ReputationUpdated", event -> {
            long userId = event.id("userId");
            long version = event.id("reputationVersion");
            var copy = reputations.findById(userId).orElseGet(() -> new UserReputation(userId));
            if (version <= copy.getVersion()) return;   // message plus ancien arrive en retard
            var average = event.body().path("newAverage");
            copy.update(average.isNumber() ? average.decimalValue() : java.math.BigDecimal.ZERO,
                    event.body().path("reviewCount").asInt(), version);
            reputations.save(copy);
        });
    }

    @RabbitListener(queues = INVITATION)
    public void invitation(Message message) {
        events.handle(message, "ReviewInvitationCreated", event -> pending.save(new PendingReview(
                event.text("invitationId"), event.id("authorId"), event.id("targetUserId"), event.id("rideId"),
                Instant.parse(event.text("expiresAt")))));
    }
}
