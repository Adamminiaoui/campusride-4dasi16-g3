package tn.campusride.ride.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Clients HTTP vers les autres services (meme montage que Booking).
 * Le builder @LoadBalanced resout les noms Eureka (http://vehicle-driver-service) et a toujours des timeouts :
 * jamais d'appel bloquant sans limite (regle D5). Le builder @Primary reste pour tout le reste, y compris
 * les appels d'Eureka lui-meme, qui ne doivent pas passer par le load balancer.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    @Primary
    @Scope("prototype")
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    @LoadBalanced
    @Scope("prototype")
    RestClient.Builder loadBalancedRestClientBuilder(
            @Value("${campusride.http.connect-timeout:2s}") Duration connectTimeout,
            @Value("${campusride.http.read-timeout:3s}") Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory);
    }
}
