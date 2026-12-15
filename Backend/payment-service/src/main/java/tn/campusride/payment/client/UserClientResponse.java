package tn.campusride.payment.client;

/**
 * Réponse minimale attendue de {@code user-service} sur {@code GET /internal/users/{id}}.
 */
public record UserClientResponse(
        Long id,
        String status,
        Boolean enabled
) {
    /**
     * Détermine si le compte utilisateur est désactivé.
     */
    public boolean isDisabled() {
        return "DISABLED".equalsIgnoreCase(status) || Boolean.FALSE.equals(enabled);
    }
}
