package tn.campusride.payment.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests unitaires de validation pour {@link RefundRequest}.
 *
 * Pas de Spring context, pas de base de données.
 * On instancie directement le Validator de Jakarta.
 */
class RefundRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    // -------------------------------------------------------------------------
    // paymentId
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("paymentId null -> violation NotNull")
    void paymentId_null_shouldFail() {
        RefundRequest req = new RefundRequest(null, BigDecimal.valueOf(10.00), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("paymentId"));
    }

    @Test
    @DisplayName("paymentId = 0 -> violation Positive")
    void paymentId_zero_shouldFail() {
        RefundRequest req = new RefundRequest(0L, BigDecimal.valueOf(10.00), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("paymentId"));
    }

    @Test
    @DisplayName("paymentId négatif -> violation Positive")
    void paymentId_negative_shouldFail() {
        RefundRequest req = new RefundRequest(-1L, BigDecimal.valueOf(10.00), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("paymentId"));
    }

    // -------------------------------------------------------------------------
    // amount
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("amount null -> violation NotNull")
    void amount_null_shouldFail() {
        RefundRequest req = new RefundRequest(1L, null, "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("amount"));
    }

    @Test
    @DisplayName("amount = 0 -> violation Positive")
    void amount_zero_shouldFail() {
        RefundRequest req = new RefundRequest(1L, BigDecimal.ZERO, "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("amount"));
    }

    @Test
    @DisplayName("amount négatif -> violation Positive")
    void amount_negative_shouldFail() {
        RefundRequest req = new RefundRequest(1L, BigDecimal.valueOf(-5.00), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("amount"));
    }

    @Test
    @DisplayName("amount avec 3 décimales -> violation Digits")
    void amount_threeDecimals_shouldFail() {
        RefundRequest req = new RefundRequest(1L, new BigDecimal("10.123"), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("amount"));
    }

    @Test
    @DisplayName("amount correct (2 décimales) -> aucune violation sur amount")
    void amount_valid_shouldPass() {
        RefundRequest req = new RefundRequest(1L, new BigDecimal("10.12"), "motif");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().equals("amount"));
    }

    // -------------------------------------------------------------------------
    // reason
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("reason de 256 caractères -> violation Size")
    void reason_tooLong_shouldFail() {
        String longReason = "a".repeat(256);
        RefundRequest req = new RefundRequest(1L, BigDecimal.valueOf(10.00), longReason);
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("reason"));
    }

    @Test
    @DisplayName("reason de 255 caractères -> aucune violation sur reason")
    void reason_exactly255_shouldPass() {
        String maxReason = "a".repeat(255);
        RefundRequest req = new RefundRequest(1L, BigDecimal.valueOf(10.00), maxReason);
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().equals("reason"));
    }

    @Test
    @DisplayName("reason null -> aucune violation (champ optionnel)")
    void reason_null_shouldPass() {
        RefundRequest req = new RefundRequest(1L, BigDecimal.valueOf(10.00), null);
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().equals("reason"));
    }

    // -------------------------------------------------------------------------
    // Cas nominal complet
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Requête valide -> aucune violation")
    void validRequest_shouldHaveNoViolations() {
        RefundRequest req = new RefundRequest(1L, new BigDecimal("25.50"), "Trajet annulé");
        Set<ConstraintViolation<RefundRequest>> violations = validator.validate(req);
        assertThat(violations).isEmpty();
    }
}
