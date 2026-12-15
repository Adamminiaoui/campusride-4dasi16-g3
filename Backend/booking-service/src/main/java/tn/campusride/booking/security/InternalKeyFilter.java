package tn.campusride.booking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protects /internal/** (D6): only other CampusRide services, which share the X-Internal-Key value,
 * may call these endpoints. The Gateway has no route to /internal/**.
 * Without a configured key every internal call is refused (fail closed).
 */
@Component
public class InternalKeyFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Internal-Key";
    private static final Logger log = LoggerFactory.getLogger(InternalKeyFilter.class);

    private final byte[] expectedKey;

    public InternalKeyFilter(@Value("${booking.internal-key:}") String internalKey) {
        this.expectedKey = internalKey.getBytes(StandardCharsets.UTF_8);
        if (internalKey.isBlank()) {
            log.warn("INTERNAL_API_KEY n'est pas defini : tous les appels /internal/** seront refuses (401).");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.equals("/internal") || path.startsWith("/internal/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expectedKey.length == 0 || provided == null
                || !MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\","
                + "\"message\":\"En-tete X-Internal-Key absent ou invalide.\","
                + "\"timestamp\":\"" + Instant.now() + "\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
