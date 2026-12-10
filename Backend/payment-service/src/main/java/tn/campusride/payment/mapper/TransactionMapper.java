package tn.campusride.payment.mapper;

import org.springframework.stereotype.Component;
import tn.campusride.payment.dto.TransactionRequest;
import tn.campusride.payment.dto.TransactionResponse;
import tn.campusride.payment.entity.Transaction;

import java.time.LocalDateTime;

/**
 * Mapper entre l'entité {@link Transaction} et ses DTOs {@link TransactionRequest} / {@link TransactionResponse}.
 */
@Component
public class TransactionMapper {

    /**
     * Convertit un {@link TransactionRequest} en entité {@link Transaction} prête à être persistée.
     */
    public Transaction toEntity(TransactionRequest request) {
        Transaction transaction = new Transaction();
        transaction.setPaymentId(request.paymentId());
        transaction.setType(request.type());
        transaction.setAmount(request.amount());
        transaction.setSuccess(request.success());
        transaction.setMessage(request.message());
        transaction.setTransactionDate(LocalDateTime.now());
        return transaction;
    }

    /**
     * Convertit une entité {@link Transaction} en {@link TransactionResponse}.
     */
    public TransactionResponse toResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getPaymentId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getSuccess(),
                transaction.getMessage(),
                transaction.getTransactionDate()
        );
    }
}
