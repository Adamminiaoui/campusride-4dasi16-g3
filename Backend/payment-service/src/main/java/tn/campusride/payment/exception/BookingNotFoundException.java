package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une réservation demandée n'existe pas dans booking-service.
 *
 * <p>Cette exception est levée lorsque l'appel REST vers booking-service
 * retourne un statut 404 ou lorsque la réponse est null.</p>
 */
public class BookingNotFoundException extends RuntimeException {

    /**
     * Construit une exception pour une réservation introuvable.
     *
     * @param bookingId identifiant de la réservation introuvable
     */
    public BookingNotFoundException(Long bookingId) {
        super("La réservation " + bookingId + " est introuvable dans booking-service.");
    }
}
