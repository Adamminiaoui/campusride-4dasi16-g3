package tn.campusride.payment.exception;

/**
 * Exception levée quand l'utilisateur est désactivé dans user-service (403).
 */
public class UserDisabledException extends RuntimeException {

    public UserDisabledException(Long userId) {
        super("L'utilisateur " + userId + " est désactivé et ne peut pas effectuer de paiement.");
    }
}
