package tn.campusride.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.campusride.payment.dto.TransactionResponse;
import tn.campusride.payment.entity.Transaction;
import tn.campusride.payment.enums.TransactionType;
import tn.campusride.payment.exception.TransactionNotFoundException;
import tn.campusride.payment.mapper.TransactionMapper;
import tn.campusride.payment.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private TransactionMapper transactionMapper;

    @InjectMocks
    private TransactionService transactionService;

    private Transaction entity;
    private TransactionResponse response;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 9, 12, 0, 0);
        entity = new Transaction(1L, 1L, TransactionType.PAYMENT, new BigDecimal("45.00"), true, "OK", now);
        response = new TransactionResponse(1L, 1L, TransactionType.PAYMENT, new BigDecimal("45.00"), true, "OK", now);
    }

    @Test
    @DisplayName("findAll -> retourne la liste des transactions")
    void findAll_returnsList() {
        when(transactionRepository.findAll()).thenReturn(List.of(entity));
        when(transactionMapper.toResponse(entity)).thenReturn(response);

        assertThat(transactionService.findAll()).hasSize(1);
    }

    @Test
    @DisplayName("findById - inexistant -> TransactionNotFoundException")
    void findById_notFound_throws() {
        when(transactionRepository.findById(9999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.findById(9999L))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    @Test
    @DisplayName("findByPayment -> retourne les transactions d'un paiement")
    void findByPayment_returnsList() {
        when(transactionRepository.findByPaymentId(1L)).thenReturn(List.of(entity));
        when(transactionMapper.toResponse(entity)).thenReturn(response);

        assertThat(transactionService.findByPayment(1L)).hasSize(1);
    }

    @Test
    @DisplayName("findByType -> retourne les transactions filtrées par type")
    void findByType_returnsList() {
        when(transactionRepository.findByType(TransactionType.PAYMENT)).thenReturn(List.of(entity));
        when(transactionMapper.toResponse(entity)).thenReturn(response);

        assertThat(transactionService.findByType(TransactionType.PAYMENT)).hasSize(1);
    }

    @Test
    @DisplayName("findBetweenDates -> retourne les transactions dans l'intervalle")
    void findBetweenDates_returnsList() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 31, 23, 59);
        when(transactionRepository.findByTransactionDateBetween(start, end)).thenReturn(List.of(entity));
        when(transactionMapper.toResponse(entity)).thenReturn(response);

        assertThat(transactionService.findBetweenDates(start, end)).hasSize(1);
    }
}
