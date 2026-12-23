package tn.campusride.ride.events;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.campusride.common.events.EventPublisher;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.entity.RideStatus;

/** R-A1 et R-A3 : cycle de vie d'un trajet. */
@Profile("crud")
@Component
public class RideEvents {
    private final EventPublisher publisher;
    public RideEvents(EventPublisher publisher) { this.publisher = publisher; }

    public void published(RideResponse ride) { publisher.publish("RidePublished", "ride.published.v1", data(ride)); }

    public void closed(RideResponse ride) {
        boolean cancelled = ride.status() == RideStatus.CANCELLED;
        publisher.publish(cancelled ? "RideCancelled" : "RideCompleted",
                cancelled ? "ride.cancelled.v1" : "ride.completed.v1", data(ride));
    }

    public void departingSoon(RideResponse ride) {
        publisher.publish("RideDepartingSoon", "ride.departing.soon.v1", data(ride));
    }

    private static Map<String, Object> data(RideResponse ride) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rideId", ride.id());
        data.put("driverId", ride.driverId());
        data.put("vehicleId", ride.vehicleId());
        data.put("departureCityId", ride.departureCityId());
        data.put("destinationCityId", ride.destinationCityId());
        data.put("departureTime", ride.departureTime().toString());
        data.put("status", ride.status().name());
        return data;
    }
}
