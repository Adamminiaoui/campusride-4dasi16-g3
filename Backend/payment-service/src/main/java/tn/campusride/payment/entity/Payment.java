package tn.campusride.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tn.campusride.payment.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entité JPA représentant un paiement dans la table {@code payments}.
 *
 * Pas de relation JPA vers les autres microservices : {@code bookingId} et
 * {@code payerId} restent de simples {@code Long}.
 */
@Entity
@Table(name = "payments", uniqueConstraints = @UniqueConstraint(name = "uk_payments_booking", columnNames = "booking_id"), indexes = {
        @Index(name = "idx_payments_payer_id", columnList = "payer_id")
})
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "bookingId est obligatoire")
    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @NotNull(message = "payerId est obligatoire")
    @Column(name = "payer_id", nullable = false)
    private Long payerId;

    @NotNull(message = "amount est obligatoire")
    @Positive(message = "amount doit être positif")
    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Size(min = 4, max = 4, message = "cardLast4 doit contenir exactement 4 caractères")
    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @NotNull(message = "status est obligatoire")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "payment_date", nullable = false)
    private LocalDateTime paymentDate;

    public Payment() {
    }

    public Payment(Long id, Long bookingId, Long payerId, BigDecimal amount,
                   String cardLast4, PaymentStatus status, LocalDateTime paymentDate) {
        this.id = id;
        this.bookingId = bookingId;
        this.payerId = payerId;
        this.amount = amount;
        this.cardLast4 = cardLast4;
        this.status = status;
        this.paymentDate = paymentDate;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public Long getPayerId() {
        return payerId;
    }

    public void setPayerId(Long payerId) {
        this.payerId = payerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCardLast4() {
        return cardLast4;
    }

    public void setCardLast4(String cardLast4) {
        this.cardLast4 = cardLast4;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public LocalDateTime getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(LocalDateTime paymentDate) {
        this.paymentDate = paymentDate;
    }

    /** Trajet paye, pour les rapports. Vide sur une ligne creee par le CRUD administrateur. */
    @Column(name = "ride_id")
    private Long rideId;

    public Long getRideId() { return rideId; }
    public void setRideId(Long rideId) { this.rideId = rideId; }
}
