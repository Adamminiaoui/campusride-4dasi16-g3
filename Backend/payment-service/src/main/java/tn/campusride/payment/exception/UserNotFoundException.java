package tn.campusride.payment.exception;

/**
 * Exception levée quand l'utilisateur cible n'existe pas dans user-service (404).
 */
public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(Long userId) {
        super("Aucun utilisateur trouvé avec l'identifiant " + userId);
    }
}
