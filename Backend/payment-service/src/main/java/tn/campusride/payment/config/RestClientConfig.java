package tn.campusride.payment.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Configuration des builders {@link RestClient.Builder}.
 *
 * IMPORTANT : En Spring Boot 4 / Spring Cloud 2025, EurekaClient utilise
 * RestClientEurekaHttpClient qui injecte le bean {@code RestClient.Builder}
 * principal (@Primary). Ce bean principal NE DOIT PAS être {@code @LoadBalanced},
 * sinon Eureka tente de résoudre sa propre URL (IP:8761) via LoadBalancer.
 *
 * On expose donc :
 * - un builder standard {@code @Primary} (utilisé par Eureka et Spring Boot)
 * - un builder dédié {@code @LoadBalanced} qualifié {@code "loadBalancedRestClientBuilder"}
 *   pour les appels inter-services par nom Eureka (ex. {@code http://user-service}).
 */
@Configuration
public class RestClientConfig {

    @Bean
    @Primary
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    @LoadBalanced
    @Qualifier("loadBalancedRestClientBuilder")
    public RestClient.Builder loadBalancedRestClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().requestFactory(factory);
    }
}
