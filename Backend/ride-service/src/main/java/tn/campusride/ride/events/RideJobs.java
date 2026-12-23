package tn.campusride.ride.events;

import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.common.events.EventHandler;
import tn.campusride.common.events.EventTopology;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.dto.SeatsRequest;
import tn.campusride.ride.dto.StatusRequest;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.repository.RideRepository;
import tn.campusride.ride.service.RideCommandService;
import tn.campusride.ride.service.RideQueryService;

/** R-A2 : compte desactive, ses trajets sont annules. R-A3 : annonce du depart deux heures avant. */
@Profile("crud")
@Component
public class RideJobs {
    static final String DISABLED = "ride.user.disabled.v1";
    static final String BOOKING_CANCELLED = "ride.booking.cancelled.v1";

    @Profile("crud")
    @Configuration
    static class Topology {
        @Bean Declarables disabledQueue() { return EventTopology.queue(DISABLED, "user.disabled.v1"); }
        @Bean Declarables bookingCancelledQueue() { return EventTopology.queue(BOOKING_CANCELLED, "booking.cancelled.v1"); }
    }

    private final EventHandler handler;
    private final RideRepository rides;
    private final RideCommandService commands;
    private final RideEvents events;
    private final Duration notice;

    public RideJobs(EventHandler handler, RideRepository rides, RideCommandService commands, RideEvents events,
                    @Value("${campusride.ride.departing-notice:2h}") Duration notice) {
        this.handler = handler;
        this.rides = rides;
        this.commands = commands;
        this.events = events;
        this.notice = notice;
    }

    @RabbitListener(queues = DISABLED)
    public void userDisabled(Message message) {
        handler.handle(message, "UserDisabled", event -> {
            long driverId = event.id("userId");
            rides.findByDriverIdAndStatusInOrderByDepartureTimeAsc(driverId, RideQueryService.ACTIVE_STATUSES).stream()
                    // Un trajet deja parti n'est pas annule : ses passagers ont voyage.
                    .filter(ride -> ride.getDepartureTime().isAfter(LocalDateTime.now())).map(r -> r.getId()).toList()
                    .forEach(id -> commands.changeStatus(id, new StatusRequest(RideStatus.CANCELLED, driverId)));
        });
    }

    /** Seulement quand Booking n'a pas deja rendu les places par l'appel synchrone. */
    @RabbitListener(queues = BOOKING_CANCELLED)
    public void bookingCancelled(Message message) {
        handler.handle(message, "BookingCancelled", event -> {
            if (event.flag("releaseSeats")) {
                commands.changeSeats(event.id("rideId"), new SeatsRequest((int) event.id("seats")));
            }
        });
    }

    @Scheduled(fixedDelayString = "${campusride.ride.departing-poll-ms:30000}", initialDelayString = "${campusride.ride.departing-start-ms:10000}")
    @Transactional
    public void announceDepartures() {
        LocalDateTime now = LocalDateTime.now();
        var soon = rides.findTop50ByStatusInAndDepartureAnnouncedFalseAndDepartureTimeBetweenOrderByDepartureTimeAsc(
                RideQueryService.ACTIVE_STATUSES, now, now.plus(notice)).stream().map(RideResponse::from).toList();
        for (RideResponse ride : soon) if (rides.markAnnounced(ride.id()) == 1) events.departingSoon(ride);
    }
}
