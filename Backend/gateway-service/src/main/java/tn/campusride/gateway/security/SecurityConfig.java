package tn.campusride.gateway.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Premier controle : un jeton invalide ou expire est refuse ici (401), l'administration exige le role ADMIN (403).
 * Les droits precis (proprietaire, conducteur...) restent verifies par chaque service, qui relit le meme jeton.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${campusride.security.jwk-set-uri}") String keys,
                                  @Value("${campusride.security.issuer}") String issuer) {
        var decoder = NimbusReactiveJwtDecoder.withJwkSetUri(keys).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(auth -> auth
                        .pathMatchers("/api/admin/**", "/dev/**").hasRole("ADMIN")
                        .anyExchange().permitAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> Mono.just(new JwtAuthenticationToken(token,
                                roles(token.getClaims())))))
                        .authenticationEntryPoint((exchange, ex) -> write(exchange, HttpStatus.UNAUTHORIZED, "Jeton absent, invalide ou expire.")))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((exchange, ex) -> write(exchange, HttpStatus.UNAUTHORIZED, "Jeton absent, invalide ou expire."))
                        .accessDeniedHandler((exchange, ex) -> write(exchange, HttpStatus.FORBIDDEN, "Votre role ne permet pas cette action.")))
                .build();
    }

    private static Collection<SimpleGrantedAuthority> roles(Map<String, Object> claims) {
        if (!(claims.get("realm_access") instanceof Map<?, ?> access) || !(access.get("roles") instanceof Collection<?> roles)) {
            return java.util.List.of();
        }
        return roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
    }

    private static Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (status == HttpStatus.UNAUTHORIZED) response.getHeaders().set("WWW-Authenticate", "Bearer");
        String body = "{\"status\":%d,\"error\":\"%s\",\"message\":\"%s\",\"timestamp\":\"%s\"}"
                .formatted(status.value(), status.getReasonPhrase(), message, Instant.now());
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
