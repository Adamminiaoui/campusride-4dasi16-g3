package tn.campusride.review.client;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.review.dto.RideReviewSummary.Ride;

@Component
public class RideSummaryClient {
    private final RestClient http;
    private final String rideUrl;
    private final String bookingUrl;
    private final String key;
    private final boolean allowCrud;

    public RideSummaryClient(RestClient.Builder builder, @Value("${RIDE_URL:}") String rideUrl,
            @Value("${review.booking.base-url:}") String bookingUrl,
            @Value("${review.booking.internal-key:}") String key,
            @Value("${B1_BOOKING_CRUD_ENABLED:false}") boolean allowCrud) {
        this.rideUrl = rideUrl.strip().replaceFirst("/+$", "");
        this.bookingUrl = bookingUrl.strip().replaceFirst("/+$", "");
        this.key = key;
        this.allowCrud = allowCrud;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        http = builder.requestFactory(factory).build();
    }

    public Ride ride(long id) {
        if (rideUrl.isBlank() || key.isBlank()) throw unavailable("Ride");
        try {
            var response = http.get().uri(rideUrl + "/internal/rides/{id}", id)
                    .header("X-Internal-Key", key).retrieve().toEntity(Ride.class);
            var ride = response.getBody();
            if (response.getStatusCode().value() != 200 || ride == null || !Long.valueOf(id).equals(ride.id())) {
                throw unavailable("Ride");
            }
            return ride;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trajet introuvable");
        } catch (RestClientException | IllegalArgumentException ex) {
            throw unavailable("Ride");
        }
    }

    public record Booking(Long rideId, Long driverId, Long passengerId, String status) {}

    // Booking has no internal participant list. Its CRUD list is opt-in for AWD only.
    public Booking[] bookings() {
        if (!allowCrud) return null;
        if (bookingUrl.isBlank()) throw unavailable("Booking");
        try {
            var response = http.get().uri(bookingUrl + "/dev/bookings")
                    .retrieve().toEntity(Booking[].class);
            if (response.getStatusCode().value() != 200) throw unavailable("Booking");
            return response.getBody();
        } catch (HttpClientErrorException.NotFound ex) {
            return null;
        } catch (RestClientException | IllegalArgumentException ex) {
            throw unavailable("Booking");
        }
    }

    private static ResponseStatusException unavailable(String service) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, service + " indisponible");
    }
}
