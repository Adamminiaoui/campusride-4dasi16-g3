package tn.campusride.payment.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tn.campusride.payment.exception.UserNotFoundException;

/**
 * Client HTTP synchrone vers {@code user-service} via Eureka ({@code http://user-service}).
 */
@Component
public class UserClient {

    private static final Logger log = LoggerFactory.getLogger(UserClient.class);

    private final RestClient restClient;

    public UserClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder loadBalancedRestClientBuilder) {
        this.restClient = loadBalancedRestClientBuilder
                .baseUrl("http://user-service")
                .build();
    }

    /**
     * Récupère les informations d'un utilisateur depuis {@code user-service}.
     *
     * @param userId identifiant de l'utilisateur
     * @return réponse utilisateur
     * @throws UserNotFoundException si {@code user-service} retourne 404
     */
    public UserClientResponse getUserById(Long userId) {
        log.info("Appel synchrone user-service pour vérifier l'utilisateur {}", userId);
        try {
            UserClientResponse response = restClient.get()
                    .uri("/internal/users/{id}", userId)
                    .retrieve()
                    .body(UserClientResponse.class);
            if (response == null) {
                throw new UserNotFoundException(userId);
            }
            return response;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new UserNotFoundException(userId);
        }
    }
}
