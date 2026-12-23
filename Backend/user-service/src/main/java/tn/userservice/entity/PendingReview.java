package tn.userservice.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** Avis que l'utilisateur est invite a laisser (evenement ReviewInvitationCreated), affiche dans son tableau de bord. */
@Entity
@Table(name = "pending_reviews")
public class PendingReview {
    @Id
    @Column(length = 36)
    private String invitationId;
    @Column(nullable = false)
    private Long authorId;
    @Column(nullable = false)
    private Long targetUserId;
    @Column(nullable = false)
    private Long rideId;
    @Column(nullable = false)
    private Instant expiresAt;

    protected PendingReview() {}
    public PendingReview(String invitationId, Long authorId, Long targetUserId, Long rideId, Instant expiresAt) {
        this.invitationId = invitationId;
        this.authorId = authorId;
        this.targetUserId = targetUserId;
        this.rideId = rideId;
        this.expiresAt = expiresAt;
    }
    public String getInvitationId() { return invitationId; }
    public Long getTargetUserId() { return targetUserId; }
    public Long getRideId() { return rideId; }
    public Instant getExpiresAt() { return expiresAt; }
}
