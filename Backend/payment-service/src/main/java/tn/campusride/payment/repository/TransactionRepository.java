package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.payment.entity.Transaction;
import tn.campusride.payment.enums.TransactionType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository Spring Data JPA pour l'entité {@link Transaction}.
 */
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByPaymentId(Long paymentId);

    List<Transaction> findByType(TransactionType type);

    List<Transaction> findByTransactionDateBetween(LocalDateTime start, LocalDateTime end);
}
