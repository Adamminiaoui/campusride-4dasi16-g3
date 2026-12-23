package tn.campusride.review.config;

import java.io.IOException;
import java.net.URI;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Appels vers http://nom-du-service : instance choisie dans Eureka, cle interne et jeton de l'utilisateur ajoutes.
 * Les URL d'un autre hote ne sont pas touchees (la cle ne part jamais ailleurs).
 */
@Configuration
public class PartnerHttpConfig {
    @Bean
    RestClientCustomizer partnerCalls(ObjectProvider<LoadBalancerClient> balancers,
                                      @Value("${review.booking.internal-key:}") String key) {
        return builder -> builder.requestInterceptor((request, body, execution) -> {
            String service = request.getURI().getHost();
            if (service == null || !service.endsWith("-service")) return execution.execute(request, body);
            var balancer = balancers.getIfAvailable();
            var instance = balancer == null ? null : balancer.choose(service);
            if (instance == null) throw new IOException("Aucune instance de " + service + " dans Eureka");
            URI target = UriComponentsBuilder.fromUri(request.getURI()).scheme(instance.isSecure() ? "https" : "http")
                    .host(instance.getHost()).port(instance.getPort()).build(true).toUri();
            var headers = request.getHeaders();
            if (!key.isBlank()) headers.set("X-Internal-Key", key);
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
                headers.setBearerAuth(token.getToken().getTokenValue());
            }
            return execution.execute(new HttpRequestWrapper(request) {
                @Override public URI getURI() { return target; }
            }, body);
        });
    }
}
