package tn.campusride.payment.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.payment.dto.TransactionResponse;
import tn.campusride.payment.entity.Transaction;
import tn.campusride.payment.enums.TransactionType;
import tn.campusride.payment.exception.TransactionNotFoundException;
import tn.campusride.payment.mapper.TransactionMapper;
import tn.campusride.payment.repository.TransactionRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Service de consultation des transactions (journal métier en lecture seule).
 */
@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final TransactionMapper transactionMapper;

    public TransactionService(TransactionRepository transactionRepository,
                              TransactionMapper transactionMapper) {
        this.transactionRepository = transactionRepository;
        this.transactionMapper = transactionMapper;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findAll() {
        return mapList(transactionRepository.findAll());
    }

    @Transactional(readOnly = true)
    public TransactionResponse findById(Long id) {
        Transaction transaction = transactionRepository.findById(id)
                .orElseThrow(() -> new TransactionNotFoundException(id));
        return transactionMapper.toResponse(transaction);
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findByPayment(Long paymentId) {
        return mapList(transactionRepository.findByPaymentId(paymentId));
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findByType(TransactionType type) {
        return mapList(transactionRepository.findByType(type));
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findBetweenDates(LocalDateTime start, LocalDateTime end) {
        return mapList(transactionRepository.findByTransactionDateBetween(start, end));
    }

    private List<TransactionResponse> mapList(List<Transaction> transactions) {
        return transactions.stream()
                .map(transactionMapper::toResponse)
                .toList();
    }
}
