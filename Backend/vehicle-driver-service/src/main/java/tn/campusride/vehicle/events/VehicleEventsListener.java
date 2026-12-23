package tn.campusride.vehicle.events;

import java.util.Map;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tn.campusride.common.events.*;
import tn.campusride.vehicle.entity.DriverAccount;
import tn.campusride.vehicle.entity.DriverReputation;
import tn.campusride.vehicle.repository.*;

/** V-A2 (compte desactive), V-A3 (trajet termine) et reputation du conducteur. */
@Component
public class VehicleEventsListener {
    static final String DISABLED = "vehicle.user.disabled.v1";
    static final String REACTIVATED = "vehicle.user.reactivated.v1";
    static final String COMPLETED = "vehicle.ride.completed.v1";
    static final String REPUTATION = "vehicle.review.reputation.updated.v1";

    @Configuration
    static class Topology {
        @Bean Declarables disabledQueue() { return EventTopology.queue(DISABLED, "user.disabled.v1"); }
        @Bean Declarables reactivatedQueue() { return EventTopology.queue(REACTIVATED, "user.reactivated.v1"); }
        @Bean Declarables completedQueue() { return EventTopology.queue(COMPLETED, "ride.completed.v1"); }
        @Bean Declarables reputationQueue() { return EventTopology.queue(REPUTATION, "review.reputation.updated.v1"); }
    }

    private final EventHandler events;
    private final EventPublisher publisher;
    private final VehicleRepository vehicles;
    private final DriverAccountRepository accounts;
    private final DriverReputationRepository reputations;
    private final int maintenanceEvery;

    public VehicleEventsListener(EventHandler events, EventPublisher publisher, VehicleRepository vehicles,
                                 DriverAccountRepository accounts, DriverReputationRepository reputations,
                                 @Value("${vehicle.maintenance.every-rides:10}") int maintenanceEvery) {
        this.events = events;
        this.publisher = publisher;
        this.vehicles = vehicles;
        this.accounts = accounts;
        this.reputations = reputations;
        this.maintenanceEvery = maintenanceEvery;
    }

    @RabbitListener(queues = DISABLED)
    public void disabled(Message message) { events.handle(message, "UserDisabled", e -> suspend(e, true)); }

    @RabbitListener(queues = REACTIVATED)
    public void reactivated(Message message) { events.handle(message, "UserReactivated", e -> suspend(e, false)); }

    private void suspend(Event event, boolean suspended) {
        long userId = event.id("userId");
        long version = event.id("accountVersion");
        var account = accounts.findById(userId).orElseGet(() -> new DriverAccount(userId));
        if (version <= account.getAccountVersion()) return;
        account.setAccountVersion(version);
        accounts.save(account);
        vehicles.findByDriverId(userId).forEach(v -> v.setSuspended(suspended));
    }

    @RabbitListener(queues = COMPLETED)
    public void rideCompleted(Message message) {
        events.handle(message, "RideCompleted", event -> vehicles.findForUpdate(event.id("vehicleId")).ifPresent(v -> {
            v.setCompletedRides(v.getCompletedRides() + 1);
            if (v.getCompletedRides() % maintenanceEvery == 0) {
                v.setMaintenanceDue(true);
                publisher.publish("VehicleMaintenanceDue", "vehicle.maintenance.due.v1", Map.of("vehicleId", v.getId(),
                        "driverId", v.getDriverId(), "completedRides", v.getCompletedRides()));
            }
        }));
    }

    @RabbitListener(queues = REPUTATION)
    public void reputation(Message message) {
        events.handle(message, "ReputationUpdated", event -> {
            long id = event.id("userId");
            long version = event.id("reputationVersion");
            var copy = reputations.findById(id).orElseGet(() -> new DriverReputation(id));
            if (version <= copy.getVersion()) return;
            var average = event.body().path("newAverage");
            copy.update(average.isNumber() ? average.decimalValue() : java.math.BigDecimal.ZERO,
                    event.body().path("reviewCount").asInt(), version);
            reputations.save(copy);
        });
    }
}
