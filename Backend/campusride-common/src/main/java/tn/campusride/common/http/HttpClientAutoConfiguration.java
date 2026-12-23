package tn.campusride.common.http;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import tn.campusride.common.security.InternalKeyFilter;

/**
 * Deux constructeurs de clients HTTP :
 * - @Primary, simple : utilise par Eureka lui-meme (il ne doit pas passer par le load balancer) ;
 * - @LoadBalanced : appels entre services, avec timeouts 2 s / 3 s, cle interne et jeton de l'utilisateur.
 */
@AutoConfiguration
@AutoConfigureBefore(name = "org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration")
public class HttpClientAutoConfiguration {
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
            @Value("${campusride.http.read-timeout:3s}") Duration readTimeout,
            @Value("${campusride.internal-key:${INTERNAL_API_KEY:}}") String internalKey) {
        // HTTP/1.1 : Tomcat n'accepte pas la montee en HTTP/2 en clair proposee par defaut.
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory).requestInterceptor((request, body, execution) -> {
            HttpHeaders headers = request.getHeaders();
            if (!internalKey.isBlank()) headers.set(InternalKeyFilter.HEADER, internalKey);
            if (headers.getFirst(HttpHeaders.AUTHORIZATION) == null && SecurityContextHolder.getContext()
                    .getAuthentication() instanceof JwtAuthenticationToken token) {
                headers.setBearerAuth(token.getToken().getTokenValue());
            }
            return execution.execute(request, body);
        });
    }
}
