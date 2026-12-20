package tn.campusride.review.invitation;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

// Test fixture only. Booking does not yet publish this proposed event.
final class C1TestProducer {
    static String event(long booking, long ride, Instant completedAt) {
        return """
                {"type":"BookingCompleted","version":1,"eventId":"%s","bookingId":%d,"rideId":%d,
                 "driverId":11,"passengerId":22,"status":"COMPLETED","completedAt":"%s"}
                """.formatted(UUID.randomUUID(), booking, ride, completedAt);
    }

    static Message message(String json) {
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).build();
    }

    static void send(RabbitTemplate rabbit, String json) {
        rabbit.send("campusride.events", "booking.completed.v1", message(json));
    }
}
