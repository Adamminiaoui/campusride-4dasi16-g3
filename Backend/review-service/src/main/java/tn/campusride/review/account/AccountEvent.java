package tn.campusride.review.account;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

record AccountEvent(UUID eventId, long userId, long accountVersion, String status, Instant occurredAt) {
    static final String DISABLE = "user.disabled.v1";
    static final String REACTIVATE = "user.reactivated.v1";

    static AccountEvent parse(ObjectMapper mapper, byte[] bytes, String key) throws IOException {
        JsonNode body = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readTree(bytes);
        boolean disabled = DISABLE.equals(key);
        String status = disabled ? "DISABLED" : "ACTIVE";
        String type = disabled ? "UserDisabled" : "UserReactivated";
        if ((!disabled && !REACTIVATE.equals(key)) || body == null
                || !type.equals(body.path("type").textValue()) || !status.equals(body.path("status").textValue())
                || positive(body, "version") != 1) {
            throw new IllegalArgumentException("Invalid account event envelope");
        }
        String id = body.path("eventId").asText();
        UUID uuid = UUID.fromString(id);
        Instant occurred = Instant.parse(body.path("occurredAt").asText());
        if (!uuid.toString().equalsIgnoreCase(id) || occurred.isBefore(Instant.EPOCH)) {
            throw new IllegalArgumentException("Invalid account event identity or date");
        }
        return new AccountEvent(uuid, positive(body, "userId"), positive(body, "accountVersion"), status, occurred);
    }

    private static long positive(JsonNode body, String name) {
        JsonNode value = body.path(name);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            throw new IllegalArgumentException("Invalid " + name);
        }
        return value.longValue();
    }
}
