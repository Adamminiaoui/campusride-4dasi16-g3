package tn.campusride.vehicle.client;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tn.campusride.vehicle.exception.RideServiceUnavailableException;

@Component
public class RideServiceClient {
    private static final Logger log = LoggerFactory.getLogger(RideServiceClient.class);

    private final RestClient restClient;
    private final String serviceName;
    private final String internalKey;

    public RideServiceClient(
            @Qualifier("rideServiceRestClientBuilder") RestClient.Builder builder,
            @Value("${ride.service.name:RIDE-SERVICE}") String serviceName,
            @Value("${campusride.internal-key:}") String internalKey) {
        this.serviceName = serviceName;
        this.internalKey = internalKey;
        // Nom Eureka, jamais d'IP ni de port fixe : le LoadBalancer le résout.
        this.restClient = builder.baseUrl("http://" + serviceName).build();
    }

    /** Vrai si Ride renvoie au moins un trajet actif (PUBLISHED ou FULL) pour ce véhicule. */
    public boolean hasActiveRide(Long vehicleId) {
        log.info("V-S2 : appel GET /internal/rides/active?vehicleId={} sur {}", vehicleId, serviceName);

        List<RideSummary> activeRides;
        try {
            activeRides = restClient.get()
                    .uri("/internal/rides/active?vehicleId={id}", vehicleId)
                    .header("X-Internal-Key", internalKey)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<RideSummary>>() {});
        } catch (RestClientResponseException ex) {
            throw new RideServiceUnavailableException(
                    "Ride Service a répondu avec HTTP " + ex.getStatusCode().value(), ex);
        } catch (RestClientException | IllegalStateException ex) {
            throw new RideServiceUnavailableException(
                    "Ride Service est injoignable via Eureka (" + serviceName + ").", ex);
        }

        if (activeRides == null) {
            throw new RideServiceUnavailableException("Ride Service a renvoyé une réponse invalide");
        }
        return !activeRides.isEmpty();
    }
}