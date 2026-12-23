package tn.campusride.payment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** P-A2 : journal des gains. Une ligne par reservation terminee et payee. */
@Entity
@Table(name = "driver_earnings", indexes = @Index(name = "idx_earnings_driver", columnList = "driver_id"))
public class DriverEarning {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "booking_id", nullable = false, unique = true)
    private Long bookingId;
    @Column(name = "ride_id", nullable = false)
    private Long rideId;
    @Column(name = "driver_id", nullable = false)
    private Long driverId;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(name = "earned_at", nullable = false)
    private LocalDateTime earnedAt;
    /** Remboursement decide par un administrateur apres le trajet : la ligne reste, mais ne compte plus. */
    @Column(nullable = false)
    private boolean refunded;

    protected DriverEarning() {}

    public DriverEarning(Long bookingId, Long rideId, Long driverId, BigDecimal amount, LocalDateTime earnedAt) {
        this.bookingId = bookingId;
        this.rideId = rideId;
        this.driverId = driverId;
        this.amount = amount;
        this.earnedAt = earnedAt;
    }

    public Long getBookingId() { return bookingId; }
    public Long getRideId() { return rideId; }
    public Long getDriverId() { return driverId; }
    public BigDecimal getAmount() { return amount; }
    public LocalDateTime getEarnedAt() { return earnedAt; }
    public boolean isRefunded() { return refunded; }
    public void setRefunded(boolean refunded) { this.refunded = refunded; }
}
