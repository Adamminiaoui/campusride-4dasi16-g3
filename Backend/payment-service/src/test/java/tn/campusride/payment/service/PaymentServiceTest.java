package tn.campusride.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.campusride.payment.dto.PaymentRequest;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.mapper.PaymentMapper;
import tn.campusride.payment.repository.PaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentMapper paymentMapper;

    @InjectMocks
    private PaymentService paymentService;

    private PaymentRequest request;
    private Payment entity;
    private PaymentResponse response;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 9, 12, 0, 0);
        request = new PaymentRequest(10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS);
        entity = new Payment(1L, 10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS, now);
        response = new PaymentResponse(1L, 10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS, now);
    }

    @Test
    @DisplayName("create - cas nominal -> retourne PaymentResponse")
    void create_nominal_returnsResponse() {
        when(paymentMapper.toEntity(request)).thenReturn(entity);
        when(paymentRepository.save(entity)).thenReturn(entity);
        when(paymentMapper.toResponse(entity)).thenReturn(response);

        PaymentResponse result = paymentService.create(request);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.bookingId()).isEqualTo(10L);
        verify(paymentRepository).save(entity);
    }

    @Test
    @DisplayName("findAll -> retourne la liste des paiements")
    void findAll_returnsList() {
        when(paymentRepository.findAll()).thenReturn(List.of(entity));
        when(paymentMapper.toResponse(entity)).thenReturn(response);

        List<PaymentResponse> result = paymentService.findAll();

        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("findById - inexistant -> PaymentNotFoundException")
    void findById_notFound_throws() {
        when(paymentRepository.findById(9999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.findById(9999L))
                .isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    @DisplayName("findByStatus -> retourne les paiements filtrés")
    void findByStatus_returnsFiltered() {
        when(paymentRepository.findByStatus(PaymentStatus.SUCCESS)).thenReturn(List.of(entity));
        when(paymentMapper.toResponse(entity)).thenReturn(response);

        List<PaymentResponse> result = paymentService.findByStatus(PaymentStatus.SUCCESS);

        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("findBetweenDates -> retourne les paiements dans l'intervalle")
    void findBetweenDates_returnsFiltered() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 31, 23, 59);
        when(paymentRepository.findByPaymentDateBetween(start, end)).thenReturn(List.of(entity));
        when(paymentMapper.toResponse(entity)).thenReturn(response);

        List<PaymentResponse> result = paymentService.findBetweenDates(start, end);

        assertThat(result).hasSize(1);
    }

    @Test
    @DisplayName("summary -> calcule totalPaid, totalRefunded, paymentCount, refundCount")
    void summary_computesTotals() {
        Payment paid = new Payment(1L, 10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS, LocalDateTime.now());
        Payment refunded = new Payment(2L, 11L, 20L, new BigDecimal("15.00"), "1234", PaymentStatus.REFUNDED, LocalDateTime.now());
        when(paymentRepository.findByPayerId(20L)).thenReturn(List.of(paid, refunded));

        PaymentSummaryResponse summary = paymentService.summary(20L);

        assertThat(summary.totalPaid()).isEqualByComparingTo(new BigDecimal("45.00"));
        assertThat(summary.totalRefunded()).isEqualByComparingTo(new BigDecimal("15.00"));
        assertThat(summary.paymentCount()).isEqualTo(1);
        assertThat(summary.refundCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("update - cas nominal -> met à jour amount, cardLast4, status")
    void update_nominal_returnsUpdated() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(entity));
        when(paymentRepository.save(any(Payment.class))).thenReturn(entity);
        when(paymentMapper.toResponse(entity)).thenReturn(response);

        PaymentResponse result = paymentService.update(1L, request);

        assertThat(result.id()).isEqualTo(1L);
        verify(paymentRepository).save(entity);
    }

    @Test
    @DisplayName("delete - inexistant -> PaymentNotFoundException")
    void delete_notFound_throws() {
        when(paymentRepository.existsById(9999L)).thenReturn(false);

        assertThatThrownBy(() -> paymentService.delete(9999L))
                .isInstanceOf(PaymentNotFoundException.class);
        verify(paymentRepository, never()).deleteById(anyLong());
    }
}
