package tn.campusride.payment.exception;

/**
 * Exception levée quand une transaction est introuvable par son identifiant.
 * Mappée en HTTP 404 par le {@link GlobalExceptionHandler}.
 */
public class TransactionNotFoundException extends RuntimeException {

    public TransactionNotFoundException(Long id) {
        super("Aucune transaction trouvée avec l'identifiant " + id);
    }
}
