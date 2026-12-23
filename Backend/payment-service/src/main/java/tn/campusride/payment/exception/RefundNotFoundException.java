package tn.campusride.payment.exception;

/**
 * Exception levée quand un remboursement est introuvable par son identifiant.
 * Mappée en HTTP 404 par le {@link GlobalExceptionHandler}.
 */
public class RefundNotFoundException extends RuntimeException {

    public RefundNotFoundException(Long id) {
        super("Aucun remboursement trouvé avec l'identifiant " + id);
    }
}
