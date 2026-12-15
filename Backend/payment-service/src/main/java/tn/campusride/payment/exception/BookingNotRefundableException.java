package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une réservation ne peut pas être remboursée.
 *
 * <p>Une réservation n'est pas remboursable si booking-service retourne
 * {@code refundable = false}, par exemple si le délai de remboursement
 * est dépassé ou si les conditions contractuelles ne le permettent pas.</p>
 */
public class BookingNotRefundableException extends RuntimeException {

    /**
     * Construit une exception pour une réservation non remboursable.
     *
     * @param bookingId identifiant de la réservation
     */
    public BookingNotRefundableException(Long bookingId) {
        super("La réservation " + bookingId + " n'est pas remboursable selon les règles métier.");
    }
}
