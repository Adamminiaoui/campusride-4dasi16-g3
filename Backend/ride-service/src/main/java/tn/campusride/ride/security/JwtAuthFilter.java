package tn.campusride.ride.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Verifie localement le JWT des appels publics (/api/**) avec le secret partage de l'equipe (HS256).
 * Meme logique que Booking : identifiant dans userId ou sub, roles dans roles.
 * L'utilisateur verifie est range dans l'attribut USER_ATTRIBUTE ; les controleurs le lisent la, jamais dans le corps.
 * Les GET sans jeton passent (recherche et villes sont publiques) ; toute ecriture exige un jeton valide.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    public static final String USER_ATTRIBUTE = "campusride.user";
    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String BEARER = "Bearer ";

    private final SecretKey key;
    private final List<String> userIdClaims;
    private final String rolesClaim;

    public JwtAuthFilter(@Value("${campusride.jwt.secret:}") String secret,
                         @Value("${campusride.jwt.secret-encoding:raw}") String encoding,
                         @Value("${campusride.jwt.user-id-claims:userId,sub}") List<String> userIdClaims,
                         @Value("${campusride.jwt.roles-claim:roles}") String rolesClaim) {
        this.key = buildKey(secret, encoding);
        this.userIdClaims = userIdClaims;
        this.rolesClaim = rolesClaim;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.equals("/api") || path.startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || header.isBlank()) {
            if ("GET".equals(request.getMethod())) {   // lecture publique : pas d'utilisateur, on laisse passer
                chain.doFilter(request, response);
                return;
            }
            reject(response, "Jeton absent : ajoutez l'en-tete Authorization: Bearer <jeton>.");
            return;
        }
        if (!header.startsWith(BEARER) || header.length() == BEARER.length()) {
            reject(response, "En-tete Authorization invalide : format attendu Bearer <jeton>.");
            return;
        }
        if (key == null) {
            reject(response, "Verification des jetons non configuree sur Ride (JWT_SECRET absent).");
            return;
        }
        Claims claims;
        try {
            claims = Jwts.parserBuilder().setSigningKey(key).setAllowedClockSkewSeconds(30).build()
                    .parseClaimsJws(header.substring(BEARER.length()).trim()).getBody();
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("JWT refuse : {}", ex.getMessage());
            reject(response, "Jeton invalide ou expire.");
            return;
        }
        if (claims.getExpiration() == null) {
            reject(response, "Jeton sans date d'expiration.");
            return;
        }
        Long userId = userId(claims);
        if (userId == null) {
            reject(response, "Jeton sans identifiant d'utilisateur.");
            return;
        }
        request.setAttribute(USER_ATTRIBUTE, new AuthenticatedUser(userId, roles(claims)));
        chain.doFilter(request, response);
    }

    private Long userId(Claims claims) {
        for (String name : userIdClaims) {
            Object value = claims.get(name.trim());
            if (value instanceof Number number) return number.longValue();
            if (value instanceof String text && text.matches("\\d{1,18}")) return Long.valueOf(text);
        }
        return null;
    }

    /** Accepte ["DRIVER"], ["ROLE_DRIVER"] ou "PASSENGER,DRIVER" ; stocke sans le prefixe ROLE_. */
    private Set<String> roles(Claims claims) {
        Object raw = claims.get(rolesClaim);
        Collection<?> values = raw instanceof Collection<?> list ? list
                : raw instanceof String text ? List.of(text.split(",")) : List.of();
        Set<String> roles = new LinkedHashSet<>();
        for (Object value : values) {
            String role = String.valueOf(value).trim().toUpperCase(Locale.ROOT);
            if (role.startsWith("ROLE_")) role = role.substring(5);
            if (!role.isEmpty()) roles.add(role);
        }
        return Set.copyOf(roles);
    }

    private static SecretKey buildKey(String secret, String encoding) {
        if (secret == null || secret.isBlank()) {
            log.warn("campusride.jwt.secret (JWT_SECRET) est vide : toute ecriture /api/** sera refusee");
            return null;
        }
        try {
            byte[] bytes = switch (encoding.trim().toLowerCase(Locale.ROOT)) {
                case "base64" -> Decoders.BASE64.decode(secret);
                case "base64url" -> Decoders.BASE64URL.decode(secret);
                default -> secret.getBytes(StandardCharsets.UTF_8);
            };
            return Keys.hmacShaKeyFor(bytes);
        } catch (RuntimeException ex) {
            log.error("campusride.jwt.secret inutilisable ({}) : toute ecriture /api/** sera refusee", ex.getMessage());
            return null;
        }
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("WWW-Authenticate", "Bearer");
        response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"" + message
                + "\",\"timestamp\":\"" + Instant.now() + "\"}");
    }
}
