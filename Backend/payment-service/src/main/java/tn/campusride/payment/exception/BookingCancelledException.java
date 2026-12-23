package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une opération est tentée sur une réservation annulée.
 *
 * <p>Une réservation annulée ne peut plus être payée. Cette exception empêche
 * les tentatives de paiement sur des réservations qui ont été annulées par
 * l'utilisateur ou le système.</p>
 */
public class BookingCancelledException extends RuntimeException {

    /**
     * Construit une exception pour une réservation annulée.
     *
     * @param bookingId identifiant de la réservation
     */
    public BookingCancelledException(Long bookingId) {
        super("La réservation " + bookingId + " a été annulée et ne peut plus être payée.");
    }
}
