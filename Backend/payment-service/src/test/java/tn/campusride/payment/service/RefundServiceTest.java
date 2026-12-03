package tn.campusride.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import tn.campusride.payment.dto.RefundRequest;
import tn.campusride.payment.dto.RefundResponse;
import tn.campusride.payment.entity.Refund;
import tn.campusride.payment.exception.DuplicateRefundException;
import tn.campusride.payment.exception.RefundNotFoundException;
import tn.campusride.payment.repository.RefundRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Tests unitaires du {@link RefundService} avec Mockito.
 *
 * NOTE Spring Boot 4 / Mockito :
 * - On utilise @ExtendWith(MockitoExtension.class) et @Mock / @InjectMocks
 *   (API Mockito pure) plutôt que @MockitoBean (annotation Spring Boot Test).
 * - @MockitoBean remplace @MockBean depuis Spring Boot 3.4+ pour les tests
 *   d'intégration Spring. Ici, pas de contexte Spring : Mockito pur suffit.
 *
 * Pas de base de données, pas de démarrage de contexte Spring.
 */
@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock
    private RefundRepository refundRepository;

    @InjectMocks
    private RefundService refundService;

    private RefundRequest validRequest;
    private Refund savedRefund;

    @BeforeEach
    void setUp() {
        validRequest = new RefundRequest(1L, new BigDecimal("25.50"), "Trajet annulé");

        // Simule un Refund "sauvegardé" avec un id généré
        savedRefund = new Refund(1L, new BigDecimal("25.50"), "Trajet annulé");
        // On injecte l'id via réflexion pour simuler la persistance
        setId(savedRefund, 1L);
    }

    // =========================================================================
    // create
    // =========================================================================

    @Test
    @DisplayName("create - cas nominal -> retourne RefundResponse avec id")
    void create_nominal_returnsResponse() {
        when(refundRepository.existsByPaymentId(1L)).thenReturn(false);
        when(refundRepository.save(any(Refund.class))).thenReturn(savedRefund);

        RefundResponse response = refundService.create(validRequest);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.paymentId()).isEqualTo(1L);
        assertThat(response.amount()).isEqualByComparingTo(new BigDecimal("25.50"));
        assertThat(response.refundedBy()).isNull();
        assertThat(response.refundedAt()).isNotNull();
        verify(refundRepository).save(any(Refund.class));
    }

    @Test
    @DisplayName("create - paymentId déjà remboursé -> DuplicateRefundException")
    void create_duplicate_throwsDuplicateRefundException() {
        when(refundRepository.existsByPaymentId(1L)).thenReturn(true);

        assertThatThrownBy(() -> refundService.create(validRequest))
                .isInstanceOf(DuplicateRefundException.class)
                .hasMessageContaining("1");

        verify(refundRepository, never()).save(any());
    }

    @Test
    @DisplayName("create - race condition -> DataIntegrityViolationException propagée")
    void create_raceCondition_propagatesDataIntegrityViolation() {
        when(refundRepository.existsByPaymentId(1L)).thenReturn(false);
        when(refundRepository.save(any(Refund.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        assertThatThrownBy(() -> refundService.create(validRequest))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // =========================================================================
    // findAll
    // =========================================================================

    @Test
    @DisplayName("findAll - retourne liste vide quand aucun remboursement")
    void findAll_empty_returnsEmptyList() {
        when(refundRepository.findAll()).thenReturn(List.of());

        List<RefundResponse> result = refundService.findAll();

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("findAll - retourne la liste mappée en DTO")
    void findAll_withData_returnsMappedList() {
        when(refundRepository.findAll()).thenReturn(List.of(savedRefund));

        List<RefundResponse> result = refundService.findAll();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).paymentId()).isEqualTo(1L);
    }

    // =========================================================================
    // findById
    // =========================================================================

    @Test
    @DisplayName("findById - id existant -> retourne RefundResponse")
    void findById_exists_returnsResponse() {
        when(refundRepository.findById(1L)).thenReturn(Optional.of(savedRefund));

        RefundResponse response = refundService.findById(1L);

        assertThat(response.id()).isEqualTo(1L);
    }

    @Test
    @DisplayName("findById - id inexistant -> RefundNotFoundException")
    void findById_notFound_throwsException() {
        when(refundRepository.findById(9999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> refundService.findById(9999L))
                .isInstanceOf(RefundNotFoundException.class)
                .hasMessageContaining("9999");
    }

    // =========================================================================
    // update
    // =========================================================================

    @Test
    @DisplayName("update - cas nominal -> amount et reason mis à jour")
    void update_nominal_updatesAmountAndReason() {
        when(refundRepository.findById(1L)).thenReturn(Optional.of(savedRefund));
        RefundRequest updateReq = new RefundRequest(99L, new BigDecimal("20.00"), "Montant corrigé");

        // Le save retourne le même objet modifié
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> inv.getArgument(0));

        RefundResponse response = refundService.update(1L, updateReq);

        assertThat(response.amount()).isEqualByComparingTo(new BigDecimal("20.00"));
        assertThat(response.reason()).isEqualTo("Montant corrigé");
        // paymentId ne doit PAS avoir changé malgré le 99L dans la requête
        assertThat(response.paymentId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("update - id inexistant -> RefundNotFoundException")
    void update_notFound_throwsException() {
        when(refundRepository.findById(9999L)).thenReturn(Optional.empty());
        RefundRequest req = new RefundRequest(1L, new BigDecimal("10.00"), null);

        assertThatThrownBy(() -> refundService.update(9999L, req))
                .isInstanceOf(RefundNotFoundException.class);
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    @DisplayName("delete - id existant -> deleteById appelé")
    void delete_exists_callsDeleteById() {
        when(refundRepository.existsById(1L)).thenReturn(true);

        refundService.delete(1L);

        verify(refundRepository).deleteById(1L);
    }

    @Test
    @DisplayName("delete - id inexistant -> RefundNotFoundException")
    void delete_notFound_throwsException() {
        when(refundRepository.existsById(9999L)).thenReturn(false);

        assertThatThrownBy(() -> refundService.delete(9999L))
                .isInstanceOf(RefundNotFoundException.class)
                .hasMessageContaining("9999");

        verify(refundRepository, never()).deleteById(anyLong());
    }

    // =========================================================================
    // Utilitaire : injecter l'id dans une entité via réflexion
    // =========================================================================
    private static void setId(Refund refund, Long id) {
        try {
            var field = Refund.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(refund, id);
        } catch (Exception e) {
            throw new RuntimeException("Impossible d'injecter l'id", e);
        }
    }
}
