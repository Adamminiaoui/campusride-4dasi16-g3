package tn.campusride.payment.exception;

import java.math.BigDecimal;

/**
 * Exception levée lorsque le montant du paiement ne correspond pas au montant de la réservation.
 *
 * <p>Cette vérification garantit la cohérence entre le montant communiqué par booking-service
 * et le montant reçu dans la requête de paiement. Toute divergence indique une incohérence
 * potentielle dans les données ou une tentative de paiement avec un montant frauduleux.</p>
 */
public class BookingAmountMismatchException extends RuntimeException {

    /**
     * Construit une exception pour une divergence de montant.
     *
     * @param bookingId identifiant de la réservation
     * @param expectedAmount montant attendu (depuis booking-service)
     * @param receivedAmount montant reçu dans la requête de paiement
     */
    public BookingAmountMismatchException(Long bookingId, BigDecimal expectedAmount, BigDecimal receivedAmount) {
        super("Le montant du paiement pour la réservation " + bookingId 
                + " ne correspond pas : attendu " + expectedAmount 
                + " TND, reçu " + receivedAmount + " TND.");
    }
}
