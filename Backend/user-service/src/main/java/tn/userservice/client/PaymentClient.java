package tn.userservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tn.userservice.exception.DownstreamUnavailableException;

@Component
public class PaymentClient {

    private final RestClient restClient;

    public PaymentClient(
            @LoadBalanced RestClient.Builder builder,
            @Value("${campusride.payment-service-url:http://payment-service}") String baseUrl) {
        this.restClient = builder.clone().baseUrl(baseUrl).build();
    }

    public PaymentSummaryResponse getSummary(Long userId) {
        try {
            return restClient.get()
                    .uri("/internal/payments/summary?userId={id}", userId)
                    .retrieve()
                    .body(PaymentSummaryResponse.class);
        } catch (RestClientResponseException ex) {
            throw new DownstreamUnavailableException(
                    "payment-service a répondu HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new DownstreamUnavailableException(
                    "payment-service est injoignable via Eureka", ex);
        } catch (IllegalStateException ex) {
            throw new DownstreamUnavailableException(
                    "payment-service n'a aucune instance disponible dans Eureka", ex);
        }
    }
}
