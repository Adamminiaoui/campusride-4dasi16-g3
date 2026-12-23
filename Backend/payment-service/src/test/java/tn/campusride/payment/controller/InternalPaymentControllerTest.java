package tn.campusride.payment.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.exception.BookingAlreadyPaidException;
import tn.campusride.payment.exception.BookingAmountMismatchException;
import tn.campusride.payment.exception.BookingCancelledException;
import tn.campusride.payment.exception.BookingNotConfirmedException;
import tn.campusride.payment.exception.BookingNotFoundException;
import tn.campusride.payment.exception.BookingNotRefundableException;
import tn.campusride.payment.exception.DuplicatePaymentException;
import tn.campusride.payment.exception.GlobalExceptionHandler;
import tn.campusride.payment.exception.PaymentDeclinedException;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.exception.UserDisabledException;
import tn.campusride.payment.exception.UserNotFoundException;
import tn.campusride.payment.service.PaymentService;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InternalPaymentControllerTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private InternalPaymentController internalPaymentController;

    private MockMvc mockMvc;

    // Corps JSON réutilisable pour processPayment
    private static final String PAYMENT_BODY =
            "{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}";
    private static final String REFUND_BODY =
            "{\"bookingId\":101,\"reason\":\"Annulé\"}";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(internalPaymentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // =========================================================================
    // POST /internal/payments — processPayment
    // =========================================================================

    @Nested
    @DisplayName("POST /internal/payments")
    class ProcessPaymentEndpoint {

        @Test
        @DisplayName("nominal → 201 Created, status COMPLETED")
        void nominal_returns201() throws Exception {
            when(paymentService.processPayment(any())).thenReturn(
                    new PaymentResponse(1L, 101L, 2L, new BigDecimal("15.00"), "4242",
                            PaymentStatus.COMPLETED, LocalDateTime.now()));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.bookingId").value(101))
                    .andExpect(jsonPath("$.payerId").value(2));
        }

        @Test
        @DisplayName("carte 0002 → 402 Payment Required")
        void card0002_returns402() throws Exception {
            when(paymentService.processPayment(any())).thenThrow(new PaymentDeclinedException());

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242420002\"}"))
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.status").value(402));
        }

        @Test
        @DisplayName("utilisateur désactivé → 403 Forbidden")
        void userDisabled_returns403() throws Exception {
            when(paymentService.processPayment(any())).thenThrow(new UserDisabledException(2L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }

        @Test
        @DisplayName("utilisateur inexistant → 404 Not Found")
        void userNotFound_returns404() throws Exception {
            when(paymentService.processPayment(any())).thenThrow(new UserNotFoundException(999L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookingId\":101,\"userId\":999,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        @DisplayName("doublon local → 409 Conflict")
        void duplicateBooking_returns409() throws Exception {
            when(paymentService.processPayment(any())).thenThrow(new DuplicatePaymentException(101L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("corps invalide (amount négatif, cardNumber vide) → 400")
        void invalidBody_returns400() throws Exception {
            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"amount\":-5,\"cardNumber\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        // --- Nouvelles erreurs booking ---

        @Test
        @DisplayName("booking introuvable → 404 Not Found")
        void bookingNotFound_returns404() throws Exception {
            when(paymentService.processPayment(any()))
                    .thenThrow(new BookingNotFoundException(101L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("101")));
        }

        @Test
        @DisplayName("booking annulé → 400 Bad Request")
        void bookingCancelled_returns400() throws Exception {
            when(paymentService.processPayment(any()))
                    .thenThrow(new BookingCancelledException(101L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("annulée")));
        }

        @Test
        @DisplayName("booking non confirmé → 400 Bad Request")
        void bookingNotConfirmed_returns400() throws Exception {
            when(paymentService.processPayment(any()))
                    .thenThrow(new BookingNotConfirmedException(101L, "PENDING"));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PENDING")));
        }

        @Test
        @DisplayName("booking déjà payé (booking-service) → 400 Bad Request")
        void bookingAlreadyPaid_returns400() throws Exception {
            when(paymentService.processPayment(any()))
                    .thenThrow(new BookingAlreadyPaidException(101L));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("déjà été payée")));
        }

        @Test
        @DisplayName("montant incorrect → 400 Bad Request avec détail des montants")
        void bookingAmountMismatch_returns400() throws Exception {
            when(paymentService.processPayment(any()))
                    .thenThrow(new BookingAmountMismatchException(
                            101L, new BigDecimal("20.00"), new BigDecimal("15.00")));

            mockMvc.perform(post("/internal/payments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PAYMENT_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("20.00")))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("15.00")));
        }
    }

    // =========================================================================
    // POST /internal/payments/refund — refundByBooking
    // =========================================================================

    @Nested
    @DisplayName("POST /internal/payments/refund")
    class RefundEndpoint {

        @Test
        @DisplayName("nominal → 200 OK, alreadyRefunded=false")
        void nominal_returns200() throws Exception {
            when(paymentService.refundByBooking(any())).thenReturn(
                    new InternalRefundResponse(1L, 1L, 101L, new BigDecimal("15.00"), "Annulé",
                            "REFUNDED", false, LocalDateTime.now()));

            mockMvc.perform(post("/internal/payments/refund")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REFUND_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.alreadyRefunded").value(false))
                    .andExpect(jsonPath("$.status").value("REFUNDED"));
        }

        @Test
        @DisplayName("idempotent (déjà remboursé) → 200 OK, alreadyRefunded=true")
        void idempotent_returns200WithFlag() throws Exception {
            when(paymentService.refundByBooking(any())).thenReturn(
                    new InternalRefundResponse(1L, 1L, 101L, new BigDecimal("15.00"), "Annulé",
                            "REFUNDED", true, LocalDateTime.now()));

            mockMvc.perform(post("/internal/payments/refund")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REFUND_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.alreadyRefunded").value(true))
                    .andExpect(jsonPath("$.status").value("REFUNDED"));
        }

        @Test
        @DisplayName("aucun paiement en base → 404")
        void paymentNotFound_returns404() throws Exception {
            when(paymentService.refundByBooking(any()))
                    .thenThrow(new PaymentNotFoundException("Aucun paiement trouvé pour la réservation 9999"));

            mockMvc.perform(post("/internal/payments/refund")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bookingId\":9999,\"reason\":\"Annulé\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        @DisplayName("booking non remboursable → 400 Bad Request")
        void bookingNotRefundable_returns400() throws Exception {
            when(paymentService.refundByBooking(any()))
                    .thenThrow(new BookingNotRefundableException(101L));

            mockMvc.perform(post("/internal/payments/refund")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REFUND_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("remboursable")));
        }

        @Test
        @DisplayName("booking introuvable → 404 Not Found")
        void bookingNotFound_returns404() throws Exception {
            when(paymentService.refundByBooking(any()))
                    .thenThrow(new BookingNotFoundException(101L));

            mockMvc.perform(post("/internal/payments/refund")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REFUND_BODY))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }
    }

    // =========================================================================
    // GET /internal/payments/booking/{bookingId}
    // =========================================================================

    @Nested
    @DisplayName("GET /internal/payments/booking/{bookingId}")
    class GetByBookingIdEndpoint {

        @Test
        @DisplayName("existe → 200 OK, status REFUNDED")
        void exists_returns200() throws Exception {
            when(paymentService.findSingleByBookingId(101L)).thenReturn(
                    new PaymentResponse(1L, 101L, 2L, new BigDecimal("15.00"), "4242",
                            PaymentStatus.REFUNDED, LocalDateTime.now()));

            mockMvc.perform(get("/internal/payments/booking/101"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REFUNDED"))
                    .andExpect(jsonPath("$.bookingId").value(101));
        }

        @Test
        @DisplayName("inexistant → 404")
        void notFound_returns404() throws Exception {
            when(paymentService.findSingleByBookingId(9999L))
                    .thenThrow(new PaymentNotFoundException("Aucun paiement trouvé pour la réservation 9999"));

            mockMvc.perform(get("/internal/payments/booking/9999"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }
    }

    // =========================================================================
    // GET /internal/payments/summary
    // =========================================================================

    @Nested
    @DisplayName("GET /internal/payments/summary")
    class SummaryEndpoint {

        @Test
        @DisplayName("userId=2 avec paiements → 200 OK avec totaux")
        void withPayments_returns200() throws Exception {
            when(paymentService.getPaymentSummary(2L)).thenReturn(
                    new PaymentSummaryResponse(2L, new BigDecimal("45"), new BigDecimal("30"), 3, 2));

            mockMvc.perform(get("/internal/payments/summary").param("userId", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(2))
                    .andExpect(jsonPath("$.totalSpent").value(45))
                    .andExpect(jsonPath("$.totalRefunded").value(30))
                    .andExpect(jsonPath("$.paymentCount").value(3))
                    .andExpect(jsonPath("$.refundCount").value(2));
        }

        @Test
        @DisplayName("userId sans paiements → 200 OK avec zéros")
        void withoutPayments_returnsZeros() throws Exception {
            when(paymentService.getPaymentSummary(1L)).thenReturn(
                    new PaymentSummaryResponse(1L, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0));

            mockMvc.perform(get("/internal/payments/summary").param("userId", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalSpent").value(0))
                    .andExpect(jsonPath("$.paymentCount").value(0));
        }

        @Test
        @DisplayName("userId absent → 400")
        void missingUserId_returns400() throws Exception {
            mockMvc.perform(get("/internal/payments/summary"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("userId=abc (non numérique) → 400")
        void nonNumericUserId_returns400() throws Exception {
            mockMvc.perform(get("/internal/payments/summary").param("userId", "abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }
}

@ExtendWith(MockitoExtension.class)
class InternalPaymentControllerTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private InternalPaymentController internalPaymentController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(internalPaymentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /internal/payments - nominal -> 201 Created")
    void processPayment_returns201() throws Exception {
        when(paymentService.processPayment(any())).thenReturn(
                new PaymentResponse(1L, 101L, 2L, new BigDecimal("15.00"), "4242",
                        PaymentStatus.COMPLETED, LocalDateTime.now())
        );

        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("POST /internal/payments - carte 0002 -> 402 Payment Required")
    void processPayment_card0002_returns402() throws Exception {
        when(paymentService.processPayment(any())).thenThrow(new PaymentDeclinedException());

        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242420002\"}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402));
    }

    @Test
    @DisplayName("POST /internal/payments - utilisateur désactivé -> 403 Forbidden")
    void processPayment_userDisabled_returns403() throws Exception {
        when(paymentService.processPayment(any())).thenThrow(new UserDisabledException(2L));

        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("POST /internal/payments - utilisateur inexistant -> 404 Not Found")
    void processPayment_userNotFound_returns404() throws Exception {
        when(paymentService.processPayment(any())).thenThrow(new UserNotFoundException(999L));

        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"userId\":999,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("POST /internal/payments - booking déjà payé -> 409 Conflict")
    void processPayment_duplicateBooking_returns409() throws Exception {
        when(paymentService.processPayment(any())).thenThrow(new DuplicatePaymentException(101L));

        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"userId\":2,\"rideId\":55,\"amount\":15.00,\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("POST /internal/payments - validation invalide -> 400 Bad Request")
    void processPayment_invalidBody_returns400() throws Exception {
        mockMvc.perform(post("/internal/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-5,\"cardNumber\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("R1 : POST /internal/payments/refund deux fois -> alreadyRefunded=true")
    void refundByBooking_idempotent_returnsAlreadyRefundedTrue() throws Exception {
        when(paymentService.refundByBooking(any())).thenReturn(
                new InternalRefundResponse(1L, 1L, 101L, new BigDecimal("15.00"), "Annulé",
                        "REFUNDED", true, LocalDateTime.now())
        );

        mockMvc.perform(post("/internal/payments/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":101,\"reason\":\"Annulé\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyRefunded").value(true))
                .andExpect(jsonPath("$.status").value("REFUNDED"));
    }

    @Test
    @DisplayName("R2 : POST /internal/payments/refund booking9999 -> 404")
    void refundByBooking_unknownBooking_returns404() throws Exception {
        when(paymentService.refundByBooking(any()))
                .thenThrow(new PaymentNotFoundException("Aucun paiement trouvé pour la réservation 9999"));

        mockMvc.perform(post("/internal/payments/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":9999,\"reason\":\"Annulé\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("R3 : GET /internal/payments/booking/101 -> 200 status=REFUNDED")
    void getByBookingId_returns200() throws Exception {
        when(paymentService.findSingleByBookingId(101L)).thenReturn(
                new PaymentResponse(1L, 101L, 2L, new BigDecimal("15.00"), "4242",
                        PaymentStatus.REFUNDED, LocalDateTime.now())
        );

        mockMvc.perform(get("/internal/payments/booking/101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));
    }

    @Test
    @DisplayName("R4 : GET /internal/payments/booking/9999 -> 404")
    void getByBookingId_unknown_returns404() throws Exception {
        when(paymentService.findSingleByBookingId(9999L))
                .thenThrow(new PaymentNotFoundException("Aucun paiement trouvé pour la réservation 9999"));

        mockMvc.perform(get("/internal/payments/booking/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("S1 : GET /internal/payments/summary?userId=2 -> 200 OK")
    void getPaymentSummary_withPayments_returns200() throws Exception {
        when(paymentService.getPaymentSummary(2L)).thenReturn(
                new PaymentSummaryResponse(2L, new BigDecimal("45"), new BigDecimal("30"), 3, 2)
        );

        mockMvc.perform(get("/internal/payments/summary").param("userId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.totalSpent").value(45))
                .andExpect(jsonPath("$.totalRefunded").value(30))
                .andExpect(jsonPath("$.paymentCount").value(3))
                .andExpect(jsonPath("$.refundCount").value(2));
    }

    @Test
    @DisplayName("S2 : GET /internal/payments/summary?userId=1 sans paiement -> 200 OK avec zéros")
    void getPaymentSummary_user1WithoutPayments_returnsZeros() throws Exception {
        when(paymentService.getPaymentSummary(1L)).thenReturn(
                new PaymentSummaryResponse(1L, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0)
        );

        mockMvc.perform(get("/internal/payments/summary").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSpent").value(0))
                .andExpect(jsonPath("$.paymentCount").value(0));
    }

    @Test
    @DisplayName("S4 : GET /internal/payments/summary sans userId -> 400")
    void getPaymentSummary_missingUserId_returns400() throws Exception {
        mockMvc.perform(get("/internal/payments/summary"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("S5 : GET /internal/payments/summary?userId=abc -> 400")
    void getPaymentSummary_nonNumericUserId_returns400() throws Exception {
        mockMvc.perform(get("/internal/payments/summary").param("userId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
