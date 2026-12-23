package tn.campusride.common.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

/** L'utilisateur connecte, lu uniquement dans le jeton verifie (claim uid), jamais dans la requete. */
public final class CurrentUser {
    private CurrentUser() {}

    public static long id() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            Long id = uid(token.getToken());
            if (id != null) return id;
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton absent ou sans identifiant CampusRide.");
    }

    public static boolean hasRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> ("ROLE_" + role).equals(a.getAuthority()));
    }

    /** Refuse (403) l'acces aux donnees d'un autre utilisateur, sauf pour un ADMIN. */
    public static void requireSelfOrAdmin(long ownerId) {
        if (id() != ownerId && !hasRole("ADMIN")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette ressource ne vous appartient pas.");
        }
    }

    static Long uid(Jwt jwt) {
        Object value = jwt.getClaims().get("uid");
        if (value instanceof Number number) return number.longValue();
        return value instanceof String text && text.matches("[1-9]\\d{0,17}") ? Long.valueOf(text) : null;
    }
}
