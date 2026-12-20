package tn.campusride.review.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountEventTest {
    @ParameterizedTest
    @ValueSource(strings = {"userId=0", "accountVersion=-1", "version=2", "eventId=bad",
            "occurredAt=tomorrow", "status=ACTIVE", "type=UserReactivated", "userId=1.5"})
    void rejectsInvalidEnvelope(String change) throws Exception {
        var mapper = new ObjectMapper();
        var node = mapper.createObjectNode().put("eventId", "7ec57205-f594-48ff-a8aa-04769432b8eb")
                .put("userId", 2).put("accountVersion", 3).put("version", 1).put("status", "DISABLED")
                .put("type", "UserDisabled").put("occurredAt", "2026-01-01T00:00:00Z");
        var parts = change.split("=");
        if (node.get(parts[0]).isNumber()) node.set(parts[0], mapper.readTree(parts[1]));
        else node.put(parts[0], parts[1]);
        byte[] bytes = node.toString().getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> AccountEvent.parse(mapper, bytes, AccountEvent.DISABLE))
                .isInstanceOf(RuntimeException.class);
    }
}
