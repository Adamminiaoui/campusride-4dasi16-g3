package tn.campusride.review.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tn.campusride.review.dto.DriverReliability.Reason;
import static tn.campusride.review.dto.DriverReliability.Reason.*;

@Component
public class DriverReliabilityClient {
    public record User(Long id, String status, List<String> roles) {}
    public record Driver(Long userId, String verificationStatus, Integer vehicleCount) {}
    public record Booking(Long id, Long driverId, String status) {}

    public static class DataUnavailable extends RuntimeException {
        private final Reason reason;
        public DataUnavailable(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }
        public Reason reason() { return reason; }
    }

    private final RestClient http;
    private final ObjectProvider<LoadBalancerClient> balancers;
    private final String userUrl;
    private final String vehicleUrl;
    private final String bookingUrl;
    private final boolean allowBookingCrud;

    public DriverReliabilityClient(RestClient.Builder builder, ObjectProvider<LoadBalancerClient> balancers,
            @Value("${USER_URL:}") String userUrl, @Value("${VEHICLE_DRIVER_URL:}") String vehicleUrl,
            @Value("${review.booking.base-url:}") String bookingUrl,
            @Value("${B2_BOOKING_CRUD_ENABLED:false}") boolean allowBookingCrud) {
        this.balancers = balancers;
        this.userUrl = userUrl;
        this.vehicleUrl = vehicleUrl;
        this.bookingUrl = bookingUrl;
        this.allowBookingCrud = allowBookingCrud;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.http = builder.requestFactory(factory).build();
    }

    public User user(long id) {
        return get("user-service", userUrl, "/internal/users/" + id, User.class, USER_UNAVAILABLE);
    }

    public Driver driver(long id) {
        return get("vehicle-driver-service", vehicleUrl, "/internal/drivers/" + id + "/status",
                Driver.class, VEHICLE_UNAVAILABLE);
    }

    public Booking[] bookings() {
        if (!allowBookingCrud) throw new DataUnavailable(BOOKING_SOURCE_DISABLED);
        return get("booking-service", bookingUrl, "/dev/bookings", Booking[].class, BOOKING_UNAVAILABLE);
    }

    private <T> T get(String service, String base, String path, Class<T> type, Reason failure) {
        try {
            if (base.isBlank()) {
                var balancer = balancers.getIfAvailable();
                var instance = balancer == null ? null : balancer.choose(service);
                if (instance == null) throw new DataUnavailable(failure);
                base = instance.getUri().toString();
            }
            var response = http.get().uri(base.strip().replaceFirst("/+$", "") + path)
                    .retrieve().toEntity(type);
            if (response.getStatusCode().value() != 200 || response.getBody() == null) {
                throw new DataUnavailable(failure);
            }
            return response.getBody();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new DataUnavailable(failure == USER_UNAVAILABLE ? USER_NOT_FOUND : failure);
        } catch (RestClientException | IllegalArgumentException | IllegalStateException ex) {
            throw new DataUnavailable(failure);
        }
    }
}
