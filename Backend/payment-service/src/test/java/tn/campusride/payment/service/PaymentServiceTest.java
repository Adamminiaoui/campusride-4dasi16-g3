package tn.campusride.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.campusride.payment.client.UserClient;
import tn.campusride.payment.client.UserClientResponse;
import tn.campusride.payment.dto.InternalPaymentRequest;
import tn.campusride.payment.dto.InternalRefundRequest;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentRequest;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.entity.Refund;
import tn.campusride.payment.entity.Transaction;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.exception.BookingNotRefundableException;
import tn.campusride.payment.exception.DuplicatePaymentException;
import tn.campusride.payment.exception.PaymentDeclinedException;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.exception.UserDisabledException;
import tn.campusride.payment.mapper.PaymentMapper;
import tn.campusride.payment.repository.PaymentRepository;
import tn.campusride.payment.repository.RefundRepository;
import tn.campusride.payment.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private RefundRepository refundRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private PaymentMapper paymentMapper;
    @Mock private UserClient userClient;
    @Mock private tn.campusride.payment.repository.DriverEarningRepository earnings;
    @Mock private tn.campusride.common.events.EventPublisher events;
    @org.mockito.Spy private org.springframework.transaction.support.TransactionOperations transactions =
            org.springframework.transaction.support.TransactionOperations.withoutTransaction();

    @InjectMocks
    private PaymentService paymentService;

    private PaymentRequest request;
    private Payment entity;
    private PaymentResponse response;

    // Réservation valide par défaut pour les tests
    private static final BigDecimal AMOUNT = new BigDecimal("15.00");
    private static final Long BOOKING_ID = 101L;
    private static final Long USER_ID = 2L;
    private static final Long RIDE_ID = 55L;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 9, 12, 0, 0);
        request  = new PaymentRequest(10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS);
        entity   = new Payment(1L, 10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS, now);
        response = new PaymentResponse(1L, 10L, 20L, new BigDecimal("45.00"), "1234", PaymentStatus.SUCCESS, now);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /** Crée une requête de paiement interne standard. */
    private InternalPaymentRequest paymentRequest(String card) {
        return new InternalPaymentRequest(BOOKING_ID, USER_ID, RIDE_ID, AMOUNT, card);
    }

    /** Stub minimal : booking valide + user actif + pas de doublon. */
    private void stubHappyPath() {
        when(userClient.getUserById(USER_ID)).thenReturn(new UserClientResponse(USER_ID, "ACTIVE", true));
        when(paymentRepository.existsByBookingIdAndStatusIn(eq(BOOKING_ID), anyList())).thenReturn(false);
    }

    // =========================================================================
    // CRUD standard (inchangé)
    // =========================================================================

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
        assertThat(paymentService.findAll()).hasSize(1);
    }

    @Test
    @DisplayName("findById - inexistant -> PaymentNotFoundException")
    void findById_notFound_throws() {
        when(paymentRepository.findById(9999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> paymentService.findById(9999L))
                .isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    @DisplayName("getPaymentSummary - userId null -> IllegalArgumentException")
    void getPaymentSummary_nullUserId_throws() {
        assertThatThrownBy(() -> paymentService.getPaymentSummary(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("getPaymentSummary - userId avec paiements -> totaux corrects")
    void getPaymentSummary_withPayments_computesTotals() {
        when(paymentRepository.sumCompletedAmountByPayerId(2L)).thenReturn(new BigDecimal("45.00"));
        when(paymentRepository.countCompletedByPayerId(2L)).thenReturn(3L);
        when(refundRepository.sumRefundedAmountByUserId(2L)).thenReturn(new BigDecimal("30.00"));
        when(refundRepository.countRefundsByUserId(2L)).thenReturn(2L);

        PaymentSummaryResponse summary = paymentService.getPaymentSummary(2L);

        assertThat(summary.userId()).isEqualTo(2L);
        assertThat(summary.totalSpent()).isEqualByComparingTo("45.00");
        assertThat(summary.totalRefunded()).isEqualByComparingTo("30.00");
        assertThat(summary.paymentCount()).isEqualTo(3L);
        assertThat(summary.refundCount()).isEqualTo(2L);
    }

    @Test
    @DisplayName("update - cas nominal -> sauvegarde et retourne le paiement mis à jour")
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

    // =========================================================================
    // processPayment — intégration booking-service
    // =========================================================================

    @Nested
    @DisplayName("processPayment")
    class ProcessPayment {

        @Test
        @DisplayName("nominal — booking valide, user actif, carte 4242 → Payment COMPLETED créé")
        void nominal_createsPaymentAndTransaction() {
            stubHappyPath();
            when(paymentRepository.save(any(Payment.class))).thenReturn(entity);
            when(paymentMapper.toResponse(entity)).thenReturn(response);

            PaymentResponse result = paymentService.processPayment(paymentRequest("4242424242424242"));

            assertThat(result.id()).isEqualTo(1L);
            verify(userClient).getUserById(USER_ID);
            verify(paymentRepository).save(any(Payment.class));
            verify(events).publish(eq("PaymentCompleted"), eq("payment.completed.v1"), anyMap());
            verify(transactionRepository).save(any(Transaction.class));
        }

        @Test
        @DisplayName("utilisateur désactivé → UserDisabledException (booking déjà vérifié)")
        void userDisabled_throws() {
            when(userClient.getUserById(USER_ID))
                    .thenReturn(new UserClientResponse(USER_ID, "DISABLED", false));

            assertThatThrownBy(() -> paymentService.processPayment(paymentRequest("4242424242424242")))
                    .isInstanceOf(UserDisabledException.class);

            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("doublon local (statut COMPLETED déjà en base) → DuplicatePaymentException")
        void localDuplicate_throws() {
            when(userClient.getUserById(USER_ID))
                    .thenReturn(new UserClientResponse(USER_ID, "ACTIVE", true));
            when(paymentRepository.existsByBookingIdAndStatusIn(eq(BOOKING_ID), anyList()))
                    .thenReturn(true);

            assertThatThrownBy(() -> paymentService.processPayment(paymentRequest("4242424242424242")))
                    .isInstanceOf(DuplicatePaymentException.class);

            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("carte refusée (finit par 0002) → PaymentDeclinedException (aucun payment enregistré)")
        void cardDeclined_throws() {
            stubHappyPath();

            assertThatThrownBy(() -> paymentService.processPayment(paymentRequest("4242424242420002")))
                    .isInstanceOf(PaymentDeclinedException.class);

            verify(paymentRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

    }

    // =========================================================================
    // refundByBooking — idempotence et intégration booking-service
    // =========================================================================

    @Nested
    @DisplayName("refundByBooking")
    class RefundByBooking {

        // --- Cas nominal (premier appel) ---

        @Test
        @DisplayName("premier appel — aucun Refund en base → crée Refund + Transaction + Payment REFUNDED, alreadyRefunded=false")
        void nominal_firstCall_createsAll() {
            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.of(entity));
            // Vérification d'idempotence : aucun Refund existant
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.empty());
            when(refundRepository.save(any(Refund.class)))
                    .thenReturn(new Refund(1L, AMOUNT, "Annulé"));

            InternalRefundResponse result = paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, "Annulé"));

            assertThat(result.alreadyRefunded()).isFalse();
            assertThat(result.status()).isEqualTo("REFUNDED");
            assertThat(result.paymentId()).isEqualTo(1L);

            verify(events).publish(eq("PaymentRefunded"), eq("payment.refunded.v1"), anyMap());
            // Toutes les écritures doivent avoir eu lieu
            verify(refundRepository).save(any(Refund.class));
            verify(paymentRepository).save(entity);
            verify(transactionRepository).save(any(Transaction.class));
        }

        @Test
        @DisplayName("premier appel sans raison → message par défaut dans la Transaction")
        void nominal_noReason_usesDefaultMessage() {
            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.of(entity));
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.empty());
            when(refundRepository.save(any(Refund.class)))
                    .thenReturn(new Refund(1L, AMOUNT, null));

            InternalRefundResponse result = paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, null));

            assertThat(result.alreadyRefunded()).isFalse();
            verify(transactionRepository).save(argThat(t ->
                    t.getMessage() != null && t.getMessage().contains(String.valueOf(BOOKING_ID))));
        }

        // --- Idempotence : deuxième appel (et suivants) ---

        @Test
        @DisplayName("deuxième appel — Refund déjà en base → retour immédiat, alreadyRefunded=true, ZERO écriture")
        void secondCall_refundExistsInDB_returnsImmediately_noWrite() {
            Refund existingRefund = new Refund(1L, AMOUNT, "Annulé");

            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.of(entity));
            // Refund déjà présent en base → doit court-circuiter
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.of(existingRefund));

            InternalRefundResponse result = paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, "Annulé"));

            // Le flag indique bien un doublon
            assertThat(result.alreadyRefunded()).isTrue();
            assertThat(result.status()).isEqualTo("REFUNDED");
            assertThat(result.paymentId()).isEqualTo(1L);
            assertThat(result.amount()).isEqualByComparingTo(AMOUNT);

            // GARANTIE : aucune écriture n'a eu lieu
            verify(refundRepository, never()).save(any());
            verify(paymentRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        @Test
        @DisplayName("deuxième appel — payment.status déjà REFUNDED ET Refund en base → alreadyRefunded=true, ZERO écriture")
        void secondCall_paymentAlreadyRefunded_andRefundExists_noWrite() {
            // Simule l'état après un premier appel réussi
            entity.setStatus(PaymentStatus.REFUNDED);
            Refund existingRefund = new Refund(1L, AMOUNT, "Trajet annulé");

            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.of(entity));
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.of(existingRefund));

            InternalRefundResponse result = paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, "Trajet annulé"));

            assertThat(result.alreadyRefunded()).isTrue();
            assertThat(result.reason()).isEqualTo("Trajet annulé");
            verify(refundRepository, never()).save(any());
            verify(paymentRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        @Test
        @DisplayName("Nième appel identique — refundCount et totalRefunded ne changent pas")
        void repeatedCalls_statisticsUnchanged() {
            // Ce test documente la garantie de non-modification des statistiques.
            // Si save() n'est jamais appelé, les compteurs en base restent inchangés.
            Refund existingRefund = new Refund(42L, AMOUNT, "Annulé");

            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.of(entity));
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.of(existingRefund));

            // Appel 2, 3, 4 — même résultat, aucune écriture
            for (int i = 0; i < 3; i++) {
                InternalRefundResponse result = paymentService.refundByBooking(
                        new InternalRefundRequest(BOOKING_ID, "Annulé"));
                assertThat(result.alreadyRefunded()).isTrue();
            }

            // save() sur aucun des trois repositories, pour aucun des trois appels
            verify(refundRepository, never()).save(any());
            verify(paymentRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        // --- Cas d'erreur ---

        @Test
        @DisplayName("paiement jamais encaissé (FAILED) → BookingNotRefundableException, aucune écriture")
        void notRefundable_throws() {
            entity.setStatus(PaymentStatus.FAILED);
            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID)).thenReturn(Optional.of(entity));
            when(refundRepository.findByPaymentId(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, "Annulé")))
                    .isInstanceOf(BookingNotRefundableException.class)
                    .hasMessageContaining("101");

            verify(refundRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
            verifyNoInteractions(events);
        }

        @Test
        @DisplayName("paiement introuvable en base → PaymentNotFoundException")
        void paymentNotFound_throws() {
            when(paymentRepository.findTopByBookingIdOrderByIdDesc(BOOKING_ID))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentService.refundByBooking(
                    new InternalRefundRequest(BOOKING_ID, "Annulé")))
                    .isInstanceOf(PaymentNotFoundException.class);

            verify(refundRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }
    }
}
