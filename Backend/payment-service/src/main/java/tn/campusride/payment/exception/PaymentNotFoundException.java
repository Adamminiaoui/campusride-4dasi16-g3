package tn.campusride.payment.exception;

/**
 * Exception levée quand un paiement est introuvable par son identifiant.
 * Mappée en HTTP 404 par le {@link GlobalExceptionHandler}.
 */
public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(Long id) {
        super("Aucun paiement trouvé avec l'identifiant " + id);
    }

    public PaymentNotFoundException(String message) {
        super(message);
    }
}
