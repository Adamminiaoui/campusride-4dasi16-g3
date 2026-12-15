package tn.campusride.vehicle.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.exception.UserServiceUnavailableException;

@Component
public class UserServiceClient {
    private static final Logger log = LoggerFactory.getLogger(UserServiceClient.class);

    private final RestClient restClient;
    private final String internalKey;

    public UserServiceClient(
            @Qualifier("userServiceRestClientBuilder") RestClient.Builder builder,
            @Value("${campusride.user-service-url:http://user-service}") String baseUrl,
            @Value("${campusride.internal-key:}") String internalKey) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.internalKey = internalKey;
    }

    public UserProfile getUser(Long userId) {
        log.info("V-S1 : appel GET /internal/users/{}", userId);

        UserProfile profile;
        try {
            profile = restClient.get()
                    .uri("/internal/users/{id}", userId)
                    .header("X-Internal-Key", internalKey)
                    .retrieve()
                    .body(UserProfile.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResourceNotFoundException("Utilisateur introuvable : " + userId);
            }
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new UserServiceUnavailableException(
                        "User Service a refusé la clé interne (X-Internal-Key). Vérifiez INTERNAL_KEY des deux services.", ex);
            }
            throw new UserServiceUnavailableException(
                    "User Service a répondu avec HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new UserServiceUnavailableException(
                    "User Service est injoignable via Eureka (user-service). Vérifiez son enregistrement et son IP.", ex);
        } catch (IllegalStateException ex) {
            throw new UserServiceUnavailableException(
                    "Aucune instance User Service disponible dans Eureka (user-service). Vérifiez son enregistrement.", ex);
        } catch (RestClientException ex) {
            throw new UserServiceUnavailableException(
                    "Échec de l'appel HTTP vers User Service (user-service).", ex);
        }

        if (profile == null) {
            throw new UserServiceUnavailableException(
                    "User Service a renvoyé une réponse vide pour l'utilisateur " + userId);
        }
        return profile;
    }
    /** Attribue le rôle DRIVER à l'utilisateur (PUT /internal/users/{id}/driver-role du User Service). */
    public void assignDriverRole(Long userId) {
        log.info("V-S1 : appel PUT /internal/users/{}/driver-role", userId);

        try {
            restClient.put()
                    .uri("/internal/users/{id}/driver-role", userId)
                    .header("X-Internal-Key", internalKey)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException | IllegalStateException ex) {
            throw toDomainException(ex, userId);
        }
    }

    private RuntimeException toDomainException(RuntimeException ex, Long userId) {
        if (ex instanceof RestClientResponseException response) {
            int code = response.getStatusCode().value();
            if (code == 404) {
                return new ResourceNotFoundException("Utilisateur introuvable : " + userId);
            }
            if (code == 401 || code == 403) {
                return new UserServiceUnavailableException(
                        "User Service a refusé la clé interne (X-Internal-Key). Vérifiez INTERNAL_KEY des deux services.", ex);
            }
            return new UserServiceUnavailableException("User Service a répondu avec HTTP " + code, ex);
        }
        if (ex instanceof ResourceAccessException) {
            return new UserServiceUnavailableException(
                    "User Service est injoignable via Eureka (user-service). Vérifiez son enregistrement et son IP.", ex);
        }
        if (ex instanceof IllegalStateException) {
            return new UserServiceUnavailableException(
                    "Aucune instance User Service disponible dans Eureka (user-service). Vérifiez son enregistrement.", ex);
        }
        return new UserServiceUnavailableException("Échec de l'appel HTTP vers User Service (user-service).", ex);
    }
}
