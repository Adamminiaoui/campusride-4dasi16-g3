package tn.campusride.gateway.route;

import java.time.Duration;
import java.util.List;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import reactor.core.publisher.Mono;

/**
 * Point d'entree unique. Chaque service a sa route, son disjoncteur et sa reponse de secours.
 * /internal/** n'est route nulle part : ces chemins repondent 404 ici.
 */
@Configuration
public class RouteConfig {
    record Target(String service, String docs, String... paths) {}

    static final List<Target> TARGETS = List.of(
            new Target("user-service", "/v3/api-docs", "/api/auth/**", "/api/users/**", "/api/universities/**", "/api/admin/users/**"),
            new Target("vehicle-driver-service", "/v3/api-docs", "/api/vehicles/**", "/api/admin/verifications/**"),
            new Target("ride-service", "/v3/api-docs", "/api/rides/**", "/api/cities/**"),
            new Target("booking-service", "/v3/api-docs", "/api/bookings/**", "/dev/bookings/**"),
            new Target("payment-service", "/v3/api-docs", "/api/payments/**", "/api/refunds/**", "/api/transactions/**", "/api/admin/payments/**"),
            new Target("review-service", "/v3/api-docs", "/api/reviews/**", "/api/admin/reports/**", "/api/admin/reviews/**", "/api/admin/drivers/**"),
            new Target("recommendation-service", "/openapi.json", "/api/recommendations/**"));

    @Bean
    RouteLocator campusRideRoutes(RouteLocatorBuilder builder, @Value("${campusride.frontend-url}") String frontend) {
        var routes = builder.routes();
        for (Target target : TARGETS) {
            String name = target.service();
            routes.route(name, r -> r.path(target.paths())
                    .filters(f -> f.circuitBreaker(c -> c.setName(name).setFallbackUri("forward:/fallback/" + name)))
                    .uri("lb://" + name));
            routes.route(name + "-docs", r -> r.path("/" + name + target.docs())
                    .filters(f -> f.stripPrefix(1).modifyResponseBody(String.class, String.class,
                            (exchange, body) -> Mono.justOrEmpty(body).map(PublicApiDocs::adapt)))
                    .uri("lb://" + name));
        }
        // Le site : tout ce qui n'est ni une API ni un chemin reserve. Toujours en dernier.
        routes.route("frontend", r -> r.order(Ordered.LOWEST_PRECEDENCE)
                .path("/**").and().not(p -> p.path("/api/**", "/internal/**", "/dev/**", "/*/internal/**",
                        "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/webjars/**", "/actuator/**"))
                .uri(frontend));
        return routes.build();
    }

    /** 8 s et non 3 : un service qui attend lui-meme un partenaire en panne (3 s) doit pouvoir rendre sa reponse partielle. */
    @Bean
    Customizer<ReactiveResilience4JCircuitBreakerFactory> circuitBreakers(
            @Value("${campusride.breaker.timeout:8s}") Duration timeout, @Value("${campusride.breaker.open:10s}") Duration open) {
        return factory -> factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(4).minimumNumberOfCalls(2).failureRateThreshold(50)
                        .waitDurationInOpenState(open).permittedNumberOfCallsInHalfOpenState(2).build())
                .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(timeout).build()).build());
    }
}
