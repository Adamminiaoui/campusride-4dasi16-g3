package tn.userservice.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Copie locale de la reputation (U-A3), utilisee quand Review Service est indisponible. */
@Entity
@Table(name = "user_reputations")
public class UserReputation {
    @Id
    private Long userId;
    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal averageRating;
    @Column(nullable = false)
    private int reviewCount;
    @Column(nullable = false)
    private long version;

    protected UserReputation() {}
    public UserReputation(Long userId) { this.userId = userId; }
    public void update(BigDecimal average, int count, long version) {
        this.averageRating = average;
        this.reviewCount = count;
        this.version = version;
    }
    public BigDecimal getAverageRating() { return averageRating; }
    public int getReviewCount() { return reviewCount; }
    public long getVersion() { return version; }
}
