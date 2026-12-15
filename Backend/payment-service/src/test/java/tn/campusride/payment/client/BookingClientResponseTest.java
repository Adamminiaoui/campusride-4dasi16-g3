package tn.campusride.payment.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests unitaires pour {@link BookingClientResponse}.
 *
 * Vérifie les méthodes utilitaires isConfirmed(), isValidForPayment(),
 * et hasMatchingAmount() sans aucune dépendance externe.
 */
@DisplayName("BookingClientResponse — méthodes utilitaires")
class BookingClientResponseTest {

    // -------------------------------------------------------------------------
    // isConfirmed()
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("isConfirmed — status CONFIRMED (majuscules) → true")
    void isConfirmed_confirmed_returnsTrue() {
        BookingClientResponse b = booking("CONFIRMED");
        assertThat(b.isConfirmed()).isTrue();
    }

    @Test
    @DisplayName("isConfirmed — status confirmed (minuscules) → true (insensible à la casse)")
    void isConfirmed_lowercase_returnsTrue() {
        BookingClientResponse b = booking("confirmed");
        assertThat(b.isConfirmed()).isTrue();
    }

    @Test
    @DisplayName("isConfirmed — status PENDING → false")
    void isConfirmed_pending_returnsFalse() {
        assertThat(booking("PENDING").isConfirmed()).isFalse();
    }

    @Test
    @DisplayName("isConfirmed — status CANCELLED → false")
    void isConfirmed_cancelled_returnsFalse() {
        assertThat(booking("CANCELLED").isConfirmed()).isFalse();
    }

    @Test
    @DisplayName("isConfirmed — status null → false")
    void isConfirmed_null_returnsFalse() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), null, false, false, false);
        assertThat(b.isConfirmed()).isFalse();
    }

    // -------------------------------------------------------------------------
    // isValidForPayment()
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("isValidForPayment — CONFIRMED, non annulée, non payée → true")
    void isValidForPayment_allGood_returnsTrue() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), "CONFIRMED", true, false, false);
        assertThat(b.isValidForPayment()).isTrue();
    }

    @Test
    @DisplayName("isValidForPayment — PENDING → false (pas confirmée)")
    void isValidForPayment_notConfirmed_returnsFalse() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), "PENDING", true, false, false);
        assertThat(b.isValidForPayment()).isFalse();
    }

    @Test
    @DisplayName("isValidForPayment — annulée (cancelled=true) → false")
    void isValidForPayment_cancelled_returnsFalse() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), "CONFIRMED", true, true, false);
        assertThat(b.isValidForPayment()).isFalse();
    }

    @Test
    @DisplayName("isValidForPayment — déjà payée (paid=true) → false")
    void isValidForPayment_alreadyPaid_returnsFalse() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), "CONFIRMED", true, false, true);
        assertThat(b.isValidForPayment()).isFalse();
    }

    // -------------------------------------------------------------------------
    // hasMatchingAmount()
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("hasMatchingAmount — 15.00 == 15.00 → true")
    void hasMatchingAmount_equalAmounts_returnsTrue() {
        BookingClientResponse b = booking("CONFIRMED");
        assertThat(b.hasMatchingAmount(new BigDecimal("15.00"))).isTrue();
    }

    @Test
    @DisplayName("hasMatchingAmount — 15.00 == 15.000 → true (compareTo)")
    void hasMatchingAmount_sameValueDifferentScale_returnsTrue() {
        BookingClientResponse b = booking("CONFIRMED");
        assertThat(b.hasMatchingAmount(new BigDecimal("15.000"))).isTrue();
    }

    @Test
    @DisplayName("hasMatchingAmount — 15.00 vs 20.00 → false")
    void hasMatchingAmount_different_returnsFalse() {
        BookingClientResponse b = booking("CONFIRMED");
        assertThat(b.hasMatchingAmount(new BigDecimal("20.00"))).isFalse();
    }

    @Test
    @DisplayName("hasMatchingAmount — expected null → false")
    void hasMatchingAmount_nullExpected_returnsFalse() {
        BookingClientResponse b = booking("CONFIRMED");
        assertThat(b.hasMatchingAmount(null)).isFalse();
    }

    @Test
    @DisplayName("hasMatchingAmount — booking amount null → false")
    void hasMatchingAmount_nullBookingAmount_returnsFalse() {
        BookingClientResponse b = new BookingClientResponse(
                101L, 2L, 55L, null, "CONFIRMED", true, false, false);
        assertThat(b.hasMatchingAmount(new BigDecimal("15.00"))).isFalse();
    }

    // -------------------------------------------------------------------------
    // Helper
    // -------------------------------------------------------------------------

    private BookingClientResponse booking(String status) {
        return new BookingClientResponse(
                101L, 2L, 55L, new BigDecimal("15.00"), status, true, false, false);
    }
}
