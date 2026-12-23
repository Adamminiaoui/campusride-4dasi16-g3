package tn.campusride.common.events;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consommation idempotente : eventId est enregistre dans processed_events dans la meme transaction que l'effet
 * metier. Un doublon est ignore ; une erreur annule tout, puis RabbitMQ reessaie et finit en file .dlq.
 * Le jeton recu n'est utilise que s'il est encore valide. Le metier ne doit jamais en dependre : l'evenement
 * porte les identifiants utiles, et les appels /internal passent avec la cle interne.
 */
public class EventHandler {
    private static final Logger log = LoggerFactory.getLogger(EventHandler.class);
    private final JdbcTemplate db;
    private final JsonMapper json;
    private final TransactionTemplate tx;
    private final JwtDecoder decoder;
    private final JwtAuthenticationConverter converter;

    public EventHandler(JdbcTemplate db, JsonMapper json, TransactionTemplate tx, JwtDecoder decoder,
                        JwtAuthenticationConverter converter) {
        this.db = db;
        this.json = json;
        this.tx = tx;
        this.decoder = decoder;
        this.converter = converter;
    }

    public void handle(Message message, String expectedType, Consumer<Event> action) {
        Event event = parse(message, expectedType);
        authenticate(message);
        try {
            tx.executeWithoutResult(status -> {
                db.update("INSERT INTO processed_events (event_id, event_type) VALUES (?,?)", event.eventId(), event.type());
                action.accept(event);
            });
            log.info("Evenement traite : {} {}", event.type(), event.eventId());
        } catch (DuplicateKeyException ex) {
            // Un doublon d'une autre table est une vraie erreur : on verifie que c'est bien l'evenement.
            Integer seen = db.queryForObject("SELECT COUNT(*) FROM processed_events WHERE event_id = ?", Integer.class, event.eventId());
            if (seen == null || seen == 0) throw ex;
            log.info("Evenement deja traite, ignore : {} {}", event.type(), event.eventId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Event parse(Message message, String expectedType) {
        JsonNode body = json.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
        Event event = new Event(null, null, null, body);
        String type = event.text("type");
        if (!type.equals(expectedType)) throw new IllegalArgumentException("Type inattendu : " + type);
        String id = java.util.UUID.fromString(event.text("eventId")).toString();
        return new Event(id, type, occurredAt(event), body);
    }

    /** Review date certains evenements avec completedAt ou createdAt au lieu de occurredAt. */
    private static Instant occurredAt(Event event) {
        for (String field : new String[] {"occurredAt", "completedAt", "createdAt"}) {
            if (event.body().hasNonNull(field)) return Instant.parse(event.text(field));
        }
        throw new IllegalArgumentException("Evenement invalide : date absente");
    }

    private void authenticate(Message message) {
        Object header = message.getMessageProperties().getHeader("Authorization");
        if (!(header instanceof String value) || !value.startsWith("Bearer ")) return;
        try {
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(converter.convert(decoder.decode(value.substring(7))));
            SecurityContextHolder.setContext(context);
        } catch (JwtException ex) {
            log.debug("Jeton du message expire ou invalide : traitement sans utilisateur");
        }
    }
}
