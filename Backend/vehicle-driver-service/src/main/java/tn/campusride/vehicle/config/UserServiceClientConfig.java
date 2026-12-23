package tn.campusride.vehicle.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class UserServiceClientConfig {
    @Bean("defaultRestClientBuilder")
    @Primary
    RestClient.Builder defaultRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean("userServiceRestClientBuilder")
    @LoadBalanced
    RestClient.Builder userServiceRestClientBuilder(
            @Value("${campusride.user-service-connect-timeout:2s}") Duration connectTimeout,
            @Value("${campusride.user-service-read-timeout:3s}") Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
