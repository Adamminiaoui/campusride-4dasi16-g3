package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository Spring Data JPA pour l'entité {@link Payment}.
 */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByBookingId(Long bookingId);

    List<Payment> findByPayerId(Long payerId);

    List<Payment> findByStatus(PaymentStatus status);

    List<Payment> findByPaymentDateBetween(LocalDateTime start, LocalDateTime end);
}
