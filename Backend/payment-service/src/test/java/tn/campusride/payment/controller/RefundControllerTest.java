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
import tn.campusride.payment.dto.RefundResponse;
import tn.campusride.payment.exception.DuplicateRefundException;
import tn.campusride.payment.exception.GlobalExceptionHandler;
import tn.campusride.payment.exception.RefundNotFoundException;
import tn.campusride.payment.service.RefundService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests du {@link RefundController} avec MockMvc en mode autonome (standaloneSetup).
 *
 * Pourquoi standaloneSetup plutôt que @WebMvcTest ?
 * - Spring Boot 4 a modifié les annotations de test (@MockitoBean remplace @MockBean).
 * - En mode autonome, on construit MockMvc manuellement avec le contrôleur et le
 *   @RestControllerAdvice, sans démarrer de contexte Spring. Cela rend les tests
 *   plus rapides, plus stables et indépendants des évolutions des annotations de test.
 * - Aucune dépendance à XAMPP : le service est mocké, aucune connexion MySQL n'est ouverte.
 *
 * NOTE Spring Boot 4 / Jackson 3 :
 * - Jackson 3 utilise tools.jackson.* (au lieu de com.fasterxml.jackson.*).
 * - Dans standaloneSetup, MockMvc utilise le convertisseur de message par défaut du
 *   contexte Spring Boot (MappingJackson2HttpMessageConverter configuré avec Jackson 3).
 * - On ne crée pas d'ObjectMapper manuellement : on sérialise le JSON à la main dans
 *   les tests pour éviter toute dépendance à l'API Jackson qui a changé.
 */
@ExtendWith(MockitoExtension.class)
class RefundControllerTest {

    @Mock
    private RefundService refundService;

    @InjectMocks
    private RefundController refundController;

    private MockMvc mockMvc;

    private RefundResponse sampleResponse;

    @BeforeEach
    void setUp() {
        // Mode autonome : on enregistre manuellement le @RestControllerAdvice
        mockMvc = MockMvcBuilders
                .standaloneSetup(refundController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        sampleResponse = new RefundResponse(
                1L, 1L, new BigDecimal("25.50"), "Trajet annulé",
                null, LocalDateTime.of(2026, 11, 26, 21, 0, 0)
        );
    }

    // =========================================================================
    // POST /api/refunds -> 201
    // =========================================================================

    @Test
    @DisplayName("POST /api/refunds - cas nominal -> 201 + Location header + body")
    void create_nominal_returns201() throws Exception {
        when(refundService.create(any())).thenReturn(sampleResponse);

        mockMvc.perform(post("/api/refunds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":1,\"amount\":25.50,\"reason\":\"Trajet annul\\u00e9\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/refunds/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.paymentId").value(1))
                .andExpect(jsonPath("$.amount").value(25.50));
    }

    @Test
    @DisplayName("POST /api/refunds - body invalide (amount nul) -> 400")
    void create_invalidBody_returns400() throws Exception {
        // amount = null => violation @NotNull
        String badJson = "{\"paymentId\":1,\"reason\":\"motif\"}";

        mockMvc.perform(post("/api/refunds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /api/refunds - amount négatif -> 400")
    void create_negativeAmount_returns400() throws Exception {
        String badJson = "{\"paymentId\":2,\"amount\":-5}";

        mockMvc.perform(post("/api/refunds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("POST /api/refunds - doublon paymentId -> 409")
    void create_duplicate_returns409() throws Exception {
        when(refundService.create(any()))
                .thenThrow(new DuplicateRefundException(1L));

        mockMvc.perform(post("/api/refunds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":1,\"amount\":25.50,\"reason\":\"Doublon\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(containsString("remboursement")));
    }

    @Test
    @DisplayName("POST /api/refunds - JSON mal formé -> 400")
    void create_malformedJson_returns400() throws Exception {
        mockMvc.perform(post("/api/refunds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // =========================================================================
    // GET /api/refunds -> 200
    // =========================================================================

    @Test
    @DisplayName("GET /api/refunds -> 200 avec liste")
    void findAll_returns200() throws Exception {
        when(refundService.findAll()).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/refunds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(1));
    }

    // =========================================================================
    // GET /api/refunds/{id} -> 200 ou 404 ou 400
    // =========================================================================

    @Test
    @DisplayName("GET /api/refunds/1 -> 200")
    void findById_exists_returns200() throws Exception {
        when(refundService.findById(1L)).thenReturn(sampleResponse);

        mockMvc.perform(get("/api/refunds/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("GET /api/refunds/9999 -> 404")
    void findById_notFound_returns404() throws Exception {
        when(refundService.findById(9999L)).thenThrow(new RefundNotFoundException(9999L));

        mockMvc.perform(get("/api/refunds/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("9999")));
    }

    @Test
    @DisplayName("GET /api/refunds/abc -> 400 (identifiant non numérique)")
    void findById_nonNumeric_returns400() throws Exception {
        mockMvc.perform(get("/api/refunds/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // =========================================================================
    // PUT /api/refunds/{id} -> 200 ou 404
    // =========================================================================

    @Test
    @DisplayName("PUT /api/refunds/1 -> 200")
    void update_nominal_returns200() throws Exception {
        RefundResponse updated = new RefundResponse(
                1L, 1L, new BigDecimal("20.00"), "Montant corrig\u00e9",
                null, LocalDateTime.now()
        );
        when(refundService.update(eq(1L), any())).thenReturn(updated);

        mockMvc.perform(put("/api/refunds/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":1,\"amount\":20.00,\"reason\":\"Montant corrig\\u00e9\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(20.00))
                .andExpect(jsonPath("$.reason").value("Montant corrig\u00e9"));
    }

    @Test
    @DisplayName("PUT /api/refunds/9999 -> 404")
    void update_notFound_returns404() throws Exception {
        when(refundService.update(eq(9999L), any()))
                .thenThrow(new RefundNotFoundException(9999L));

        mockMvc.perform(put("/api/refunds/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":1,\"amount\":20.00}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // =========================================================================
    // DELETE /api/refunds/{id} -> 204 ou 404
    // =========================================================================

    @Test
    @DisplayName("DELETE /api/refunds/1 -> 204 No Content")
    void delete_exists_returns204() throws Exception {
        mockMvc.perform(delete("/api/refunds/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("DELETE /api/refunds/9999 -> 404")
    void delete_notFound_returns404() throws Exception {
        doThrow(new RefundNotFoundException(9999L)).when(refundService).delete(9999L);

        mockMvc.perform(delete("/api/refunds/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // =========================================================================
    // Format de réponse d'erreur commun
    // =========================================================================

    @Test
    @DisplayName("Format d'erreur : champs status, error, message, timestamp présents")
    void errorFormat_hasRequiredFields() throws Exception {
        when(refundService.findById(1L)).thenThrow(new RefundNotFoundException(1L));

        mockMvc.perform(get("/api/refunds/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
