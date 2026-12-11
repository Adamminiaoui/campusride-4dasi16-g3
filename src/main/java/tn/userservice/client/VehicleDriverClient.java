package tn.userservice.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tn.userservice.exception.DownstreamUnavailableException;

@Component
public class VehicleDriverClient {

    private final RestClient restClient;

    public VehicleDriverClient(
            @Qualifier("vehicleServiceRestClientBuilder") RestClient.Builder builder,
            @Value("${campusride.vehicle-service-url:http://vehicle-driver-service}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public DriverStatusResponse getDriverStatus(Long userId) {
        try {
            return restClient.get()
                    .uri("/internal/drivers/{id}/status", userId)
                    .retrieve()
                    .body(DriverStatusResponse.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return new DriverStatusResponse(userId, "NONE", 0);   // aucun dossier conducteur
            }
            throw new DownstreamUnavailableException(
                    "vehicle-driver-service a répondu HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new DownstreamUnavailableException(
                    "vehicle-driver-service est injoignable via Eureka", ex);
        }
          catch (IllegalStateException ex) {
            throw new DownstreamUnavailableException(
                    "vehicle-driver-service n'a aucune instance disponible dans Eureka", ex);
        }
    }
}