package tn.campusride.review.invitation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tn.campusride.review.client.BookingClient;

public class InvitationConsumer {
    private final ObjectMapper json;
    private final Clock clock;
    private final BookingClient booking;
    private final InvitationStore store;

    public InvitationConsumer(ObjectMapper json, Clock clock, BookingClient booking, InvitationStore store) {
        this.json = json;
        this.clock = clock;
        this.booking = booking;
        this.store = store;
    }

    @RabbitListener(queues = InvitationConfiguration.QUEUE)
    public void consume(Message message) throws IOException {
        var event = BookingCompleted.parse(message.getBody(), json, clock.instant());
        if (store.processed(event)) return;
        // A1 eligibility is symmetric in Booking. No transaction is held during the HTTP call.
        if (!booking.isEligible(event.rideId(), event.driverId(), event.passengerId())) {
            throw new IllegalArgumentException("Booking does not confirm eligibility");
        }
        store.register(event);
    }
}
