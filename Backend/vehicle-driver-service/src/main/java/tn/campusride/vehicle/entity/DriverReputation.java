package tn.campusride.vehicle.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Copie locale de la reputation d'un conducteur, recue par l'evenement ReputationUpdated. */
@Entity
@Table(name = "driver_reputations")
public class DriverReputation {
    @Id
    private Long driverId;
    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal averageRating;
    @Column(nullable = false)
    private int reviewCount;
    @Column(nullable = false)
    private long version;

    protected DriverReputation() {}
    public DriverReputation(Long driverId) { this.driverId = driverId; }
    public void update(BigDecimal average, int count, long version) {
        this.averageRating = average;
        this.reviewCount = count;
        this.version = version;
    }
    public BigDecimal getAverageRating() { return averageRating; }
    public int getReviewCount() { return reviewCount; }
    public long getVersion() { return version; }
}
