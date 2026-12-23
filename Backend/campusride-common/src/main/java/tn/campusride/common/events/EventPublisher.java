package tn.campusride.common.events;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publication fiable : l'evenement est ecrit dans outbox_events DANS la transaction metier. S'il y a rollback,
 * il disparait aussi ; si RabbitMQ est arrete, il attend et part plus tard (OutboxDispatcher).
 */
public class EventPublisher {
    private final JdbcTemplate db;
    private final JsonMapper json;

    public EventPublisher(JdbcTemplate db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String type, String routingKey, Map<String, ?> data) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String eventId = UUID.randomUUID().toString();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", type);
        message.put("version", 1);
        message.put("eventId", eventId);
        message.put("occurredAt", now.toString());
        message.putAll(data);
        String token = SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt
                ? jwt.getToken().getTokenValue() : null;
        db.update("INSERT INTO outbox_events (event_id, routing_key, payload, user_token, created_at) VALUES (?,?,?,?,?)",
                eventId, routingKey, json.writeValueAsString(message), token, Timestamp.from(now));
    }
}
