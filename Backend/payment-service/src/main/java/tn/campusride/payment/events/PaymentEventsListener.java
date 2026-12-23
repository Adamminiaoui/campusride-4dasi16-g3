package tn.campusride.payment.events;

import java.time.LocalDateTime;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tn.campusride.common.events.EventHandler;
import tn.campusride.common.events.EventTopology;
import tn.campusride.payment.entity.DriverEarning;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.repository.DriverEarningRepository;
import tn.campusride.payment.repository.PaymentRepository;
import tn.campusride.payment.service.PaymentService;

/** P-A1 : reservation annulee, remboursement. P-A2 : reservation terminee, gain du conducteur. */
@Component
public class PaymentEventsListener {
    static final String CANCELLED = "payment.booking.cancelled.v1";
    static final String COMPLETED = "payment.booking.completed.v1";

    @Configuration
    static class Topology {
        @Bean Declarables bookingCancelledQueue() { return EventTopology.queue(CANCELLED, "booking.cancelled.v1"); }
        @Bean Declarables bookingCompletedQueue() { return EventTopology.queue(COMPLETED, "booking.completed.v1"); }
    }

    private final EventHandler handler;
    private final PaymentService payments;
    private final PaymentRepository rows;
    private final DriverEarningRepository earnings;

    public PaymentEventsListener(EventHandler handler, PaymentService payments, PaymentRepository rows,
                                 DriverEarningRepository earnings) {
        this.handler = handler;
        this.payments = payments;
        this.rows = rows;
        this.earnings = earnings;
    }

    @RabbitListener(queues = CANCELLED)
    public void bookingCancelled(Message message) {
        handler.handle(message, "BookingCancelled", event -> {
            long bookingId = event.id("bookingId");
            // Jamais payee, ou deja remboursee par l'appel synchrone de Booking : rien a faire.
            if (rows.findTopByBookingIdOrderByIdDesc(bookingId).filter(p -> isPaid(p.getStatus())).isPresent()) {
                payments.refund(bookingId, event.text("reason"), "booking-service");
            }
        });
    }

    @RabbitListener(queues = COMPLETED)
    public void bookingCompleted(Message message) {
        handler.handle(message, "BookingCompleted", event -> {
            long bookingId = event.id("bookingId");
            // Le montant vient de notre paiement, pas du message.
            rows.findTopByBookingIdOrderByIdDesc(bookingId).filter(p -> isPaid(p.getStatus()))
                    .filter(p -> earnings.findByBookingId(bookingId).isEmpty())
                    .ifPresent(p -> earnings.save(new DriverEarning(bookingId, event.id("rideId"), event.id("driverId"),
                            p.getAmount(), LocalDateTime.now())));
        });
    }

    private static boolean isPaid(PaymentStatus status) {
        return status == PaymentStatus.COMPLETED || status == PaymentStatus.SUCCESS;
    }
}
