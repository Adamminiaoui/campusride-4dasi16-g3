package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une réservation n'est pas dans un état confirmé.
 *
 * <p>Un paiement ne peut être effectué que pour une réservation dont le statut
 * est "CONFIRMED". Les autres statuts (PENDING, CANCELLED, COMPLETED) ne sont
 * pas autorisés pour un nouveau paiement.</p>
 */
public class BookingNotConfirmedException extends RuntimeException {

    /**
     * Construit une exception pour une réservation non confirmée.
     *
     * @param bookingId identifiant de la réservation
     * @param currentStatus statut actuel de la réservation
     */
    public BookingNotConfirmedException(Long bookingId, String currentStatus) {
        super("La réservation " + bookingId + " n'est pas confirmée (statut actuel : " 
                + currentStatus + "). Seules les réservations confirmées peuvent être payées.");
    }
}
