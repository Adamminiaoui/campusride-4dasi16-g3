package tn.campusride.ride.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tn.campusride.ride.client.VehicleServiceException.Reason;
import tn.campusride.common.security.InternalKeyFilter;

/**
 * Appel synchrone Ride -> Vehicle & Driver (R-S1, puis R-B1 et R-B2).
 * Adresse = nom Eureka, jamais d'IP ni de port ; timeouts 2 s / 3 s (HttpClientConfig) ; cle interne transmise.
 * Toute panne (service arrete, timeout, erreur 5xx, cle refusee) devient UNAVAILABLE : le controleur repond 503.
 */
@Profile("crud")
@Component
public class VehicleClient {
    private static final Logger log = LoggerFactory.getLogger(VehicleClient.class);

    private final RestClient http;

    public VehicleClient(@LoadBalanced RestClient.Builder builder,
                         @Value("${campusride.vehicle.base-url}") String baseUrl,
                         @Value("${campusride.internal-key:}") String internalKey) {
        this.http = builder.baseUrl(baseUrl).defaultHeader(InternalKeyFilter.HEADER, internalKey).build();
    }

    public VehicleValidity checkValidity(Long vehicleId, Long driverId) {
        try {
            VehicleValidity validity = http.get()
                    .uri("/internal/vehicles/{id}/validity?driverId={driverId}", vehicleId, driverId)
                    .retrieve()
                    .body(VehicleValidity.class);
            if (validity == null) throw new VehicleServiceException(Reason.UNAVAILABLE, "Reponse vide de Vehicle & Driver", null);
            return validity;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new VehicleServiceException(Reason.NOT_FOUND, "Vehicule introuvable : " + vehicleId, ex);
            }
            // 401 = cles internes differentes entre services ; 5xx = panne. Dans les deux cas, on ne peut pas trancher.
            log.warn("Vehicle & Driver a repondu {} pour le vehicule {}", ex.getStatusCode(), vehicleId);
            throw new VehicleServiceException(Reason.UNAVAILABLE, "Vehicle & Driver a repondu " + ex.getStatusCode(), ex);
        } catch (RestClientException | IllegalStateException ex) {
            // Connexion refusee, timeout, service absent d'Eureka, JSON illisible.
            log.warn("Vehicle & Driver injoignable pour le vehicule {} : {}", vehicleId, ex.getMessage());
            throw new VehicleServiceException(Reason.UNAVAILABLE, "Vehicle & Driver injoignable", ex);
        }
    }
}
