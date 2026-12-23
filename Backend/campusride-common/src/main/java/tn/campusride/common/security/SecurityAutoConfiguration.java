package tn.campusride.common.security;

import jakarta.servlet.http.HttpServletResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.campusride.common.error.ApiErrors;
import tn.campusride.common.error.CommonExceptionHandler;

/**
 * Securite commune (Keycloak) :
 * signature verifiee avec les cles publiques lues sur l'adresse INTERNE de Keycloak (jwk-set-uri),
 * claim iss compare a l'adresse EXTERNE attendue (issuer). On n'utilise pas issuer-uri : la decouverte au
 * demarrage echouerait dans Docker, ou ces deux adresses sont differentes.
 */
// Avant celles de Spring Boot : sinon sa securite par defaut remplace la notre.
@AutoConfiguration(beforeName = {
        "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.rsocket.RSocketSecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
        "org.springframework.boot.security.oauth2.server.resource.autoconfigure.servlet.OAuth2ResourceServerAutoConfiguration"})
public class SecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    JwtDecoder jwtDecoder(@Value("${campusride.security.jwk-set-uri:${KEYCLOAK_JWK_SET_URI:http://localhost:8180/realms/campusride/protocol/openid-connect/certs}}") String jwkSetUri,
                          @Value("${campusride.security.issuer:${KEYCLOAK_ISSUER:http://localhost:8180/realms/campusride}}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), expirationRequired()));
        return decoder;
    }

    /** Un jeton sans date d'expiration serait valable pour toujours : refuse. */
    public static OAuth2TokenValidator<Jwt> expirationRequired() {
        return jwt -> jwt.getExpiresAt() != null ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "exp absent", null));
    }

    @Bean
    @ConditionalOnMissingBean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(realmRoles());
        return converter;
    }

    /** realm_access.roles : ["DRIVER"] devient l'autorite Spring ROLE_DRIVER. */
    static Converter<Jwt, Collection<GrantedAuthority>> realmRoles() {
        return jwt -> {
            if (!(jwt.getClaims().get("realm_access") instanceof Map<?, ?> access)
                    || !(access.get("roles") instanceof Collection<?> roles)) return List.of();
            return roles.stream().<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
        };
    }

    /** Partie web : absente quand un test demarre l'application sans serveur. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Web {

    @Bean
    CommonExceptionHandler commonExceptionHandler() { return new CommonExceptionHandler(); }

    /** /internal/** est autorise ici car deja filtre par la cle interne ; la Gateway ne le route jamais. */
    @Bean
    @ConditionalOnMissingBean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter converter,
            @Value("${campusride.security.public-get:}") String[] publicGet,
            @Value("${campusride.security.public-any:}") String[] publicAny,
            @Value("${campusride.internal-key:${INTERNAL_API_KEY:}}") String internalKey) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(new InternalKeyFilter(internalKey),
                    org.springframework.security.web.access.intercept.AuthorizationFilter.class)
            .authorizeHttpRequests(auth -> {
                auth.requestMatchers("/internal/**", "/error", "/actuator/health", "/actuator/health/**",
                        "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll();
                auth.requestMatchers(HttpMethod.GET, "/api/*/hello").permitAll();
                if (publicGet.length > 0) auth.requestMatchers(HttpMethod.GET, publicGet).permitAll();
                if (publicAny.length > 0) auth.requestMatchers(publicAny).permitAll();
                auth.requestMatchers("/api/admin/**", "/dev/**").hasRole("ADMIN");
                auth.anyRequest().authenticated();
            })
            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint((request, response, ex) -> unauthorized(response)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, ex) -> unauthorized(response))
                .accessDeniedHandler((request, response, ex) ->
                    ApiErrors.write(response, HttpStatus.FORBIDDEN, "Votre role ne permet pas cette action.")));
        return http.build();
    }

    private static void unauthorized(HttpServletResponse response) throws java.io.IOException {
        response.setHeader("WWW-Authenticate", "Bearer");
        ApiErrors.write(response, HttpStatus.UNAUTHORIZED, "Jeton absent, invalide ou expire.");
    }

    /** En-tete X-Instance : montre quelle instance a repondu (preuve du load balancing). */
    @Bean
    FilterRegistrationBean<OncePerRequestFilter> instanceHeaderFilter(Environment env) {
        String instance = env.getProperty("spring.application.name") + ":"
                + env.getProperty("HOSTNAME", "local") + ":" + env.getProperty("server.port", "8080");
        OncePerRequestFilter filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response,
                    jakarta.servlet.FilterChain chain) throws jakarta.servlet.ServletException, java.io.IOException {
                response.setHeader("X-Instance", instance);
                chain.doFilter(request, response);
            }
        };
        var registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Integer.MIN_VALUE);
        return registration;
    }
}
}
