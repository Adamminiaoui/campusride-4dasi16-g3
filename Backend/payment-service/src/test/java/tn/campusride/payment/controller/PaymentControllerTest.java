package tn.campusride.payment.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.exception.GlobalExceptionHandler;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.service.PaymentService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentController paymentController;

    private MockMvc mockMvc;
    private PaymentResponse sampleResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(paymentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        sampleResponse = new PaymentResponse(
                1L, 10L, 20L, new BigDecimal("45.00"), "1234",
                PaymentStatus.SUCCESS, LocalDateTime.of(2026, 12, 9, 12, 0, 0)
        );
    }

    @Test
    @DisplayName("POST /api/payments -> 201 Created + Location")
    void create_returns201() throws Exception {
        when(paymentService.create(any())).thenReturn(sampleResponse);

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":10,\"payerId\":20,\"amount\":45.00,\"cardLast4\":\"1234\",\"status\":\"SUCCESS\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/payments/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    @DisplayName("POST /api/payments - montant négatif -> 400")
    void create_negativeAmount_returns400() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":10,\"payerId\":20,\"amount\":-10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("GET /api/payments -> 200 OK")
    void findAll_returns200() throws Exception {
        when(paymentService.findAll()).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/payments/9999 -> 404")
    void findById_notFound_returns404() throws Exception {
        when(paymentService.findById(9999L)).thenThrow(new PaymentNotFoundException(9999L));

        mockMvc.perform(get("/api/payments/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/payments/status/SUCCESS -> 200 OK")
    void findByStatus_returns200() throws Exception {
        when(paymentService.findByStatus(PaymentStatus.SUCCESS)).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/payments/status/SUCCESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/payments/date -> 200 OK")
    void findBetweenDates_returns200() throws Exception {
        when(paymentService.findBetweenDates(any(), any())).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/payments/date")
                        .param("start", "2026-12-01T00:00:00")
                        .param("end", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/payments/summary?userId=20 -> 200 OK")
    void summary_returns200() throws Exception {
        when(paymentService.summary(20L)).thenReturn(
                new PaymentSummaryResponse(20L, new BigDecimal("45.00"), BigDecimal.ZERO, 1, 0)
        );

        mockMvc.perform(get("/api/payments/summary").param("userId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(20))
                .andExpect(jsonPath("$.totalSpent").value(45.00))
                .andExpect(jsonPath("$.paymentCount").value(1));
    }

    @Test
    @DisplayName("PUT /api/payments/1 -> 200")
    void update_returns200() throws Exception {
        when(paymentService.update(eq(1L), any())).thenReturn(sampleResponse);

        mockMvc.perform(put("/api/payments/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":10,\"payerId\":20,\"amount\":45.00,\"cardLast4\":\"1234\",\"status\":\"SUCCESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("DELETE /api/payments/9999 -> 404")
    void delete_notFound_returns404() throws Exception {
        doThrow(new PaymentNotFoundException(9999L)).when(paymentService).delete(9999L);

        mockMvc.perform(delete("/api/payments/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
