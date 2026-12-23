package tn.campusride.booking.config;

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
 * HTTP clients for calls to the other services.
 * The load-balanced builder resolves Eureka names (http://payment-service) and always has timeouts
 * (team rule: never a blocking call without a timeout). The plain @Primary builder stays for every
 * other user, Eureka's own registry calls included: they must not go through the load balancer.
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
            @Value("${booking.http.connect-timeout:2s}") Duration connectTimeout,
            @Value("${booking.http.read-timeout:3s}") Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory);
    }
}
