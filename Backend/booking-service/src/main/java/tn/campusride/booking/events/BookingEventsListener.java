package tn.campusride.booking.events;

import java.time.LocalDateTime;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.booking.service.BookingLifecycle;
import tn.campusride.common.events.EventHandler;
import tn.campusride.common.events.EventTopology;

/** B-A1 (trajet annule), B-A2 (compte desactive), depart imminent, et statut de paiement. */
@Profile("crud")
@Component
public class BookingEventsListener {
    static final String RIDE_CANCELLED = "booking.ride.cancelled.v1";
    static final String DEPARTING = "booking.ride.departing.soon.v1";
    static final String USER_DISABLED = "booking.user.disabled.v1";
    static final String PAID = "booking.payment.completed.v1";
    static final String REFUNDED = "booking.payment.refunded.v1";

    @Profile("crud")
    @Configuration
    static class Topology {
        @Bean Declarables rideCancelledQueue() { return EventTopology.queue(RIDE_CANCELLED, "ride.cancelled.v1"); }
        @Bean Declarables departingQueue() { return EventTopology.queue(DEPARTING, "ride.departing.soon.v1"); }
        @Bean Declarables userDisabledQueue() { return EventTopology.queue(USER_DISABLED, "user.disabled.v1"); }
        @Bean Declarables paidQueue() { return EventTopology.queue(PAID, "payment.completed.v1"); }
        @Bean Declarables refundedQueue() { return EventTopology.queue(REFUNDED, "payment.refunded.v1"); }
    }

    private final EventHandler handler;
    private final BookingRepository bookings;
    private final BookingLifecycle lifecycle;

    public BookingEventsListener(EventHandler handler, BookingRepository bookings, BookingLifecycle lifecycle) {
        this.handler = handler;
        this.bookings = bookings;
        this.lifecycle = lifecycle;
    }

    /** Payment rembourse ensuite chaque reservation en recevant BookingCancelled. */
    @RabbitListener(queues = RIDE_CANCELLED)
    public void rideCancelled(Message message) {
        handler.handle(message, "RideCancelled", event -> {
            long driverId = event.id("driverId");
            bookings.findByRideIdAndStatusInOrderById(event.id("rideId"), BookingLifecycle.ACTIVE)
                    .forEach(b -> lifecycle.cancelAndAnnounce(b.getId(), driverId, "RIDE_CANCELLED", false));
        });
    }

    /** Les voyages a venir du passager ; ceux deja partis ne changent pas. Ride rend les places. */
    @RabbitListener(queues = USER_DISABLED)
    public void userDisabled(Message message) {
        handler.handle(message, "UserDisabled", event -> {
            long userId = event.id("userId");
            LocalDateTime now = LocalDateTime.now();
            bookings.findByPassengerIdAndStatusInOrderByCreatedAtDesc(userId, BookingLifecycle.ACTIVE).stream()
                    .filter(b -> b.getDepartureTime() == null || b.getDepartureTime().isAfter(now))
                    .forEach(b -> lifecycle.cancelAndAnnounce(b.getId(), userId, "USER_DISABLED", true));
        });
    }

    @RabbitListener(queues = DEPARTING)
    public void departingSoon(Message message) {
        handler.handle(message, "RideDepartingSoon", event -> bookings
                .findByRideIdAndStatusInOrderById(event.id("rideId"), BookingLifecycle.ACTIVE)
                .forEach(b -> bookings.findForUpdate(b.getId()).orElseThrow().setDepartureLocked(true)));
    }

    @RabbitListener(queues = PAID)
    public void paid(Message message) {
        handler.handle(message, "PaymentCompleted", event -> bookings.findForUpdate(event.id("bookingId"))
                // Les deux files sont independantes : un paiement recu apres son remboursement ne l'efface pas.
                .filter(b -> !"REFUNDED".equals(b.getPaymentStatus())).ifPresent(b -> b.setPaymentStatus("PAID")));
    }

    @RabbitListener(queues = REFUNDED)
    public void refunded(Message message) {
        handler.handle(message, "PaymentRefunded", event -> bookings.findForUpdate(event.id("bookingId"))
                .ifPresent(b -> b.setPaymentStatus("REFUNDED")));
    }
}
