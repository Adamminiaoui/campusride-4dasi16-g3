package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une réservation possède déjà un paiement valide (409).
 */
public class DuplicatePaymentException extends RuntimeException {

    public DuplicatePaymentException(Long bookingId) {
        super("Un paiement existe déjà pour la réservation " + bookingId);
    }
}
