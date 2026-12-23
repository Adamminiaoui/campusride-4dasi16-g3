package tn.campusride.common.events;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/**
 * Message lu dans RabbitMQ. Format commun, repris de Review Service :
 * { "type":"BookingCompleted", "version":1, "eventId":"uuid", "occurredAt":"...Z", ...champs metier }.
 */
public record Event(String eventId, String type, Instant occurredAt, JsonNode body) {
    public long id(String field) {
        JsonNode value = body.path(field);
        if (!value.isIntegralNumber() || value.longValue() <= 0) throw invalid(field);
        return value.longValue();
    }

    public String text(String field) {
        JsonNode value = body.path(field);
        if (!value.isString() || value.stringValue().isBlank()) throw invalid(field);
        return value.stringValue();
    }

    public boolean flag(String field) { return body.path(field).asBoolean(false); }

    private static IllegalArgumentException invalid(String field) {
        return new IllegalArgumentException("Evenement invalide : champ " + field);
    }
}
