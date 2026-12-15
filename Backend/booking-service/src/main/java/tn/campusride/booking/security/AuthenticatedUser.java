package tn.campusride.booking.security;

import java.util.Set;

/** The caller of a public endpoint, read from a verified JWT. Never taken from the request body. */
public record AuthenticatedUser(Long id, Set<String> roles) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
