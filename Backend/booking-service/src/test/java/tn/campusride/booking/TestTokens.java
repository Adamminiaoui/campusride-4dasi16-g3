package tn.campusride.booking;

import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import tn.campusride.common.security.SecurityAutoConfiguration;

/** Remplace Keycloak dans les tests : meme forme de jeton, signe avec une cle de test. */
@TestConfiguration
class TestTokens {
    @Bean
    JwtDecoder jwtDecoder() {
        var key = new SecretKeySpec(BookAndPayIntegrationTest.SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(),
                SecurityAutoConfiguration.expirationRequired()));
        return decoder;
    }
}
