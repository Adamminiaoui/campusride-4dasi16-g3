package tn.campusride.review.invitation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.*;

class BookingCompletedTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @Test void readsProposedContract() throws Exception {
        var data = C1TestProducer.message(C1TestProducer.event(1, 2, now));
        var event = BookingCompleted.parse(data.getBody(), json, now);
        assertThat(event.driverId()).isEqualTo(11);
        assertThat(event.passengerId()).isEqualTo(22);
        assertThat(event.completedAt()).isEqualTo(now);
    }

    @ParameterizedTest
    @CsvSource({"COMPLETED,CANCELLED", "BookingCompleted,BookingCreated", "2026-01,2027-01",
            "passengerId,missing", "eventId,unknown", "version,unknown", "completedAt,unknown"})
    void rejectsInvalidEnvelope(String original, String replacement) {
        var data = C1TestProducer.message(C1TestProducer.event(1, 2, now).replace(original, replacement));
        assertThatThrownBy(() -> BookingCompleted.parse(data.getBody(), json, now)).isInstanceOf(RuntimeException.class);
    }

    @Test void rejectsSelfReviewAndInvalidIds() {
        for (String data : new String[]{C1TestProducer.event(0, 2, now), C1TestProducer.event(1, -2, now),
                C1TestProducer.event(1, 2, now).replace(":22,", ":11,")}) {
            assertThatThrownBy(() -> BookingCompleted.parse(C1TestProducer.message(data).getBody(), json, now))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
