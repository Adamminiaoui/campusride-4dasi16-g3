package tn.userservice.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Collection;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.userservice.dto.*;
import tn.userservice.entity.Role;
import tn.userservice.entity.University;
import tn.userservice.entity.User;
import tn.userservice.events.UserEvents;
import tn.userservice.exception.ApiException;
import tn.userservice.identity.IdentitySync;
import tn.userservice.identity.KeycloakClient;
import tn.userservice.repository.RoleRepository;
import tn.userservice.repository.UniversityRepository;
import tn.userservice.repository.UserRepository;

/** Inscription et connexion : le profil est dans user_db, le compte et le mot de passe sont dans Keycloak. */
@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UniversityRepository universityRepository;
    private final KeycloakClient keycloak;
    private final JwtDecoder decoder;
    private final UserEvents events;
    private final TransactionTemplate tx;
    private final IdentitySync identities;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository, UniversityRepository universityRepository,
                       KeycloakClient keycloak, JwtDecoder decoder, UserEvents events, TransactionTemplate tx, IdentitySync identities) {
        this.identities = identities;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.universityRepository = universityRepository;
        this.keycloak = keycloak;
        this.decoder = decoder;
        this.events = events;
        this.tx = tx;
    }

    /**
     * U-A1. L'appel a Keycloak est fait hors transaction. S'il echoue, la ligne est retiree :
     * il ne reste pas de profil sans compte, et UserRegistered n'est publie qu'une fois le compte utilisable.
     */
    public RegisterResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = tx.execute(status -> save(request, email));
        try {
            keycloak.createUser(user.getId(), email, user.getFirstName(), user.getLastName(),
                    request.password(), List.of("PASSENGER"));
        } catch (RuntimeException ex) {
            boolean alreadyInKeycloak = ex instanceof ApiException api && api.getStatus() == HttpStatus.CONFLICT;
            tx.executeWithoutResult(status -> userRepository.deleteById(user.getId()));
            if (!alreadyInKeycloak) removeAccount(email);
            throw ex;
        }
        tx.executeWithoutResult(status -> events.registered(user));
        return new RegisterResponse(user.getId(), user.getFirstName(), user.getLastName(), email, List.of("PASSENGER"));
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        identities.syncBeforeLogin(email);
        String token = keycloak.login(email, request.password());
        Jwt jwt = decoder.decode(token);
        Long id = Long.valueOf(String.valueOf(jwt.getClaims().get("uid")));
        // Desactive en base mais pas encore dans Keycloak : on refuse quand meme.
        boolean active = Boolean.TRUE.equals(tx.execute(status -> userRepository.findById(id)
                .map(u -> u.getStatus() == User.Status.ACTIVE).orElse(false)));
        if (!active) throw new ApiException(HttpStatus.FORBIDDEN, "Compte désactivé");
        return new AuthResponse(token, id, roles(jwt));
    }

    private User save(RegisterRequest request, String email) {
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
        }
        University university = universityRepository.findById(request.universityId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Université inexistante : " + request.universityId()));
        Role passenger = roleRepository.findByName(Role.Name.PASSENGER)
                .orElseThrow(() -> new IllegalStateException("Rôle PASSENGER absent de la base"));
        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPhone(request.phone());
        user.setStatus(User.Status.ACTIVE);
        user.setUniversity(university);
        user.setRoles(new HashSet<>(Set.of(passenger)));
        return userRepository.saveAndFlush(user);
    }

    private void removeAccount(String email) {
        try {
            keycloak.deleteUser(email);
        } catch (RuntimeException ex) {
            log.warn("Compte Keycloak d'une inscription annulee non supprime : {}", ex.getMessage());
        }
    }

    private static List<String> roles(Jwt jwt) {
        if (!(jwt.getClaims().get("realm_access") instanceof Map<?, ?> access)
                || !(access.get("roles") instanceof Collection<?> roles)) return List.of();
        var known = java.util.Arrays.stream(Role.Name.values()).map(Enum::name).toList();
        return roles.stream().map(String::valueOf).filter(known::contains).sorted().toList();
    }
}
