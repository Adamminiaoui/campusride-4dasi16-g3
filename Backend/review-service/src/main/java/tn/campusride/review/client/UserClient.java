package tn.campusride.review.client;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.review.dto.ReportDetail.Account;

@Component
public class UserClient {
    private final RestClient http;
    private final String baseUrl;
    private final ObjectProvider<LoadBalancerClient> balancers;

    public UserClient(RestClient.Builder builder, @Value("${USER_URL:}") String baseUrl,
                      ObjectProvider<LoadBalancerClient> balancers) {
        this.baseUrl = baseUrl.strip().replaceFirst("/+$", "");
        this.balancers = balancers;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        http = builder.requestFactory(factory).build();
    }

    private String endpoint() {
        if (!baseUrl.isEmpty()) return baseUrl;
        var balancer = balancers.getIfAvailable();
        if (balancer == null) throw unavailable();
        var instance = balancer.choose("user-service");
        if (instance == null) throw unavailable();
        return instance.getUri().toString();
    }

    // Only the fields needed for moderation are read from InternalUserResponse.
    private record Profile(Long id, String firstName, String lastName, String status) {}

    public Account find(Long id) {
        try {
            var response = http.get().uri(endpoint() + "/internal/users/{id}", id)
                    .retrieve().toEntity(Profile.class);
            var profile = response.getBody();
            if (response.getStatusCode().value() != 200 || profile == null || !id.equals(profile.id())
                    || profile.firstName() == null || profile.lastName() == null
                    || !("ACTIVE".equals(profile.status()) || "DISABLED".equals(profile.status()))) {
                throw unavailable();
            }
            return new Account(id, profile.firstName(), profile.lastName(), profile.status(), true);
        } catch (HttpClientErrorException.NotFound missing) {
            return Account.missing(id);
        } catch (RestClientException | IllegalArgumentException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User Service indisponible");
    }
}
