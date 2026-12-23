package tn.campusride.payment.exception;

/**
 * Exception levée lorsqu'une tentative de paiement est effectuée sur une réservation déjà payée.
 *
 * <p>Cette exception empêche les paiements en double en se basant sur l'état
 * {@code paid} renvoyé par booking-service. Elle complète la vérification locale
 * effectuée par payment-service dans sa propre base de données.</p>
 */
public class BookingAlreadyPaidException extends RuntimeException {

    /**
     * Construit une exception pour une réservation déjà payée.
     *
     * @param bookingId identifiant de la réservation
     */
    public BookingAlreadyPaidException(Long bookingId) {
        super("La réservation " + bookingId + " a déjà été payée selon booking-service.");
    }
}
