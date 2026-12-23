package tn.campusride.review.invitation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

public record BookingCompleted(UUID eventId, long bookingId, long rideId, long driverId,
                               long passengerId, Instant completedAt) {
    static BookingCompleted parse(byte[] bytes, ObjectMapper json, Instant now) throws IOException {
        JsonNode body = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readTree(bytes);
        if (body == null || !"BookingCompleted".equals(body.path("type").textValue())
                || !"COMPLETED".equals(body.path("status").textValue())
                || !body.path("version").isIntegralNumber() || !body.path("version").canConvertToInt()
                || body.path("version").intValue() != 1) {
            throw new IllegalArgumentException("Invalid BookingCompleted envelope");
        }
        var eventId = UUID.fromString(body.path("eventId").asText());
        var completed = Instant.parse(body.path("completedAt").asText());
        long driver = positive(body, "driverId");
        long passenger = positive(body, "passengerId");
        if (driver == passenger || completed.isAfter(now) || completed.isBefore(Instant.EPOCH)
                || !eventId.toString().equalsIgnoreCase(body.path("eventId").asText())) {
            throw new IllegalArgumentException("Invalid BookingCompleted data");
        }
        return new BookingCompleted(eventId, positive(body, "bookingId"), positive(body, "rideId"),
                driver, passenger, completed);
    }

    private static long positive(JsonNode body, String key) {
        JsonNode value = body.path(key);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            throw new IllegalArgumentException("Invalid " + key);
        }
        return value.longValue();
    }
}
