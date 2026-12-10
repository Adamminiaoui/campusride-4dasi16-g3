package tn.campusride.payment.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tn.campusride.payment.dto.TransactionResponse;
import tn.campusride.payment.enums.TransactionType;
import tn.campusride.payment.exception.GlobalExceptionHandler;
import tn.campusride.payment.exception.TransactionNotFoundException;
import tn.campusride.payment.service.TransactionService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TransactionControllerTest {

    @Mock
    private TransactionService transactionService;

    @InjectMocks
    private TransactionController transactionController;

    private MockMvc mockMvc;
    private TransactionResponse sampleResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(transactionController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        sampleResponse = new TransactionResponse(
                1L, 1L, TransactionType.PAYMENT, new BigDecimal("45.00"),
                true, "Paiement accepté", LocalDateTime.of(2026, 12, 9, 12, 0, 0)
        );
    }

    @Test
    @DisplayName("GET /api/transactions -> 200 OK")
    void findAll_returns200() throws Exception {
        when(transactionService.findAll()).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/transactions/9999 -> 404")
    void findById_notFound_returns404() throws Exception {
        when(transactionService.findById(9999L)).thenThrow(new TransactionNotFoundException(9999L));

        mockMvc.perform(get("/api/transactions/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/transactions/payment/1 -> 200 OK")
    void findByPayment_returns200() throws Exception {
        when(transactionService.findByPayment(1L)).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/transactions/payment/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/transactions/type/PAYMENT -> 200 OK")
    void findByType_returns200() throws Exception {
        when(transactionService.findByType(TransactionType.PAYMENT)).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/transactions/type/PAYMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/transactions/date -> 200 OK")
    void findBetweenDates_returns200() throws Exception {
        when(transactionService.findBetweenDates(any(), any())).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/transactions/date")
                        .param("start", "2026-12-01T00:00:00")
                        .param("end", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }
}
