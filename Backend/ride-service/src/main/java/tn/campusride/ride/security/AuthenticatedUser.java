package tn.campusride.ride.security;

import java.util.Set;

/** L'appelant d'un endpoint public, lu dans un JWT verifie. Jamais pris dans le corps de la requete. */
public record AuthenticatedUser(Long id, Set<String> roles) {
    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
