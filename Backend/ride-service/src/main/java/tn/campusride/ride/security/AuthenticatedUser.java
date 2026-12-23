package tn.campusride.ride.security;

import java.util.Set;

/** L'appelant d'un endpoint public, lu dans un JWT verifie. Jamais pris dans le corps de la requete. */
public record AuthenticatedUser(Long id, Set<String> roles) {
    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    /** Lit le jeton Keycloak deja verifie par la securite commune ; 401 s'il est absent. */
    public static AuthenticatedUser current() {
        Set<String> roles = new java.util.HashSet<>();
        for (String role : new String[] {"PASSENGER", "DRIVER", "ADMIN"}) {
            if (tn.campusride.common.security.CurrentUser.hasRole(role)) roles.add(role);
        }
        return new AuthenticatedUser(tn.campusride.common.security.CurrentUser.id(), roles);
    }
}
