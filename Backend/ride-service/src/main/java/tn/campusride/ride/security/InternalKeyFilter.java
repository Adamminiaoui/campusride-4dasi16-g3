package tn.campusride.ride.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protege /internal/** : seuls les autres microservices, qui connaissent la cle partagee, y accedent.
 * La cle vient de la propriete campusride.internal-key (variable INTERNAL_KEY), jamais du code.
 * Sans cle configuree, tout appel interne est refuse (on ne laisse jamais la porte ouverte par defaut).
 */
@Component
public class InternalKeyFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Internal-Key";

    private final byte[] expectedKey;

    public InternalKeyFilter(@Value("${campusride.internal-key:}") String internalKey) {
        this.expectedKey = internalKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expectedKey.length == 0 || provided == null
                // Comparaison a temps constant : ne revele pas la cle caractere par caractere.
                || !MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Cle interne "
                    + HEADER + " absente ou invalide.\",\"timestamp\":\"" + Instant.now() + "\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
