package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository Spring Data JPA pour l'entité {@link Payment}.
 */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByBookingId(Long bookingId);

    Optional<Payment> findTopByBookingIdOrderByIdDesc(Long bookingId);

    boolean existsByBookingIdAndStatusIn(Long bookingId, List<PaymentStatus> statuses);

    List<Payment> findByPayerId(Long payerId);

    List<Payment> findByStatus(PaymentStatus status);

    List<Payment> findByPaymentDateBetween(LocalDateTime start, LocalDateTime end);

    /**
     * Calcule le montant total dépensé par un utilisateur sur ses paiements
     * complétés (COMPLETED / SUCCESS) ou remboursés (REFUNDED).
     * Retourne 0 si aucun paiement éligible n'existe.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p " +
           "WHERE p.payerId = :userId AND p.status IN (" +
           "tn.campusride.payment.enums.PaymentStatus.COMPLETED, " +
           "tn.campusride.payment.enums.PaymentStatus.SUCCESS, " +
           "tn.campusride.payment.enums.PaymentStatus.REFUNDED)")
    BigDecimal sumCompletedAmountByPayerId(@Param("userId") Long userId);

    /**
     * Compte le nombre de paiements complétés (COMPLETED / SUCCESS) ou remboursés (REFUNDED)
     * d'un utilisateur.
     */
    @Query("SELECT COUNT(p) FROM Payment p " +
           "WHERE p.payerId = :userId AND p.status IN (" +
           "tn.campusride.payment.enums.PaymentStatus.COMPLETED, " +
           "tn.campusride.payment.enums.PaymentStatus.SUCCESS, " +
           "tn.campusride.payment.enums.PaymentStatus.REFUNDED)")
    long countCompletedByPayerId(@Param("userId") Long userId);
}
