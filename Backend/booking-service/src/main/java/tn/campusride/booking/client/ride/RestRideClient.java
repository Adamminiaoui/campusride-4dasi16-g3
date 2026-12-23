package tn.campusride.booking.client.ride;

import java.util.Map;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;

/** Vrai Ride Service, trouve dans Eureka. */
@Component
@ConditionalOnProperty(name = "booking.ride.client", havingValue = "rest", matchIfMissing = true)
public class RestRideClient implements RideClient {
    private final ServiceCaller ride;

    public RestRideClient(@LoadBalanced RestClient.Builder http) { this.ride = new ServiceCaller(http, "ride-service"); }

    @Override
    public RideInfo get(Long rideId) {
        return call(rideId, RideException.Reason.CONFLICT, () -> ride.get(RideInfo.class, "/internal/rides/{id}", rideId));
    }

    @Override
    public void reserveSeats(Long rideId, int seats) { changeSeats(rideId, -seats); }

    @Override
    public void releaseSeats(Long rideId, int seats) { changeSeats(rideId, seats); }

    @Override
    public void complete(Long rideId, Long driverId) {
        call(rideId, RideException.Reason.CONFLICT, () -> ride.send(HttpMethod.PUT,
                Map.of("status", "COMPLETED", "driverId", driverId), RideInfo.class, "/internal/rides/{id}/status", rideId));
    }

    private void changeSeats(Long rideId, int delta) {
        call(rideId, RideException.Reason.FULL, () -> ride.send(HttpMethod.PUT, Map.of("delta", delta),
                RideInfo.class, "/internal/rides/{id}/seats", rideId));
    }

    private static <T> T call(Long rideId, RideException.Reason onConflict, Supplier<T> request) {
        try {
            return request.get();
        } catch (RemoteException ex) {
            if (ex.is(HttpStatus.NOT_FOUND)) {
                throw new RideException(RideException.Reason.NOT_FOUND, "Trajet introuvable : " + rideId);
            }
            if (ex.is(HttpStatus.CONFLICT)) {
                throw new RideException(onConflict, onConflict == RideException.Reason.FULL
                        ? "Plus assez de places sur ce trajet, ou trajet ferme."
                        : "Le trajet ne peut pas changer de statut : pas encore parti, ou deja clos.");
            }
            throw new RideException(RideException.Reason.UNAVAILABLE, "Ride est indisponible. Reessayez plus tard.");
        }
    }
}
