package tn.userservice.identity;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tn.campusride.common.error.RemoteException;
import tn.userservice.exception.ApiException;

/**
 * Seul point de contact avec Keycloak. Les mots de passe ne font que traverser cette classe :
 * ils ne sont ni enregistres ni journalises par CampusRide.
 */
@Component
public class KeycloakClient {
    private static final Logger log = LoggerFactory.getLogger(KeycloakClient.class);
    private static final Set<String> ROLES = Set.of("PASSENGER", "DRIVER", "ADMIN");
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};
    private final RestClient http;
    private final String serviceSecret;

    public KeycloakClient(@Value("${keycloak.internal-url}") String url, @Value("${keycloak.service-secret:}") String secret) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(url).build();
        this.serviceSecret = secret;
    }

    /** Jeton de l'utilisateur ; 401 si les identifiants sont faux, 403 si le compte est desactive. */
    public String login(String email, String password) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "password");
        form.add("client_id", "campusride-frontend");
        form.add("username", email);
        form.add("password", password);
        try {
            return token(form);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().is4xxClientError()) {
                if (ex.getResponseBodyAsString().contains("disabled")) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "Compte désactivé");
                }
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Email ou mot de passe incorrect");
            }
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Cree le compte avec l'attribut uid, que Keycloak recopie dans chaque jeton. */
    public void createUser(long uid, String email, String firstName, String lastName, String password, List<String> roles) {
        try {
            String admin = adminToken();
            http.post().uri("/admin/realms/campusride/users").headers(h -> h.setBearerAuth(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", email, "email", email, "emailVerified", true, "enabled", true,
                            "firstName", firstName, "lastName", lastName,
                            "attributes", Map.of("uid", List.of(String.valueOf(uid))),
                            "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false))))
                    .retrieve().toBodilessEntity();
            sync(email, true, roles);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) throw new ApiException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    public void deleteUser(String email) {
        try {
            String admin = adminToken();
            var user = find(admin, email);
            if (user != null) http.delete().uri("/admin/realms/campusride/users/{id}", user.get("id"))
                    .headers(h -> h.setBearerAuth(admin)).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Aligne Keycloak sur la base : compte actif ou non, et roles CampusRide. Peut etre rejoue sans effet. */
    public void sync(String email, boolean enabled, List<String> wanted) {
        try {
            String admin = adminToken();
            var user = find(admin, email);
            if (user == null) throw new IllegalStateException("Compte absent de Keycloak");
            String id = String.valueOf(user.get("id"));
            if (!Boolean.valueOf(enabled).equals(user.get("enabled"))) {
                user.put("enabled", enabled);
                http.put().uri("/admin/realms/campusride/users/{id}", id).headers(h -> h.setBearerAuth(admin))
                        .contentType(MediaType.APPLICATION_JSON).body(user).retrieve().toBodilessEntity();
            }
            var current = http.get().uri("/admin/realms/campusride/users/{id}/role-mappings/realm", id)
                    .headers(h -> h.setBearerAuth(admin)).retrieve().body(LIST);
            List<String> names = current == null ? List.of() : current.stream().map(r -> String.valueOf(r.get("name"))).toList();
            var all = http.get().uri("/admin/realms/campusride/roles").headers(h -> h.setBearerAuth(admin)).retrieve().body(LIST);
            if (all == null) throw new IllegalStateException("Roles Keycloak illisibles");
            change(admin, id, HttpMethod.POST, all.stream().filter(r -> ROLES.contains(r.get("name"))
                    && wanted.contains(r.get("name")) && !names.contains(r.get("name"))).toList());
            change(admin, id, HttpMethod.DELETE, all.stream().filter(r -> ROLES.contains(r.get("name"))
                    && !wanted.contains(r.get("name")) && names.contains(r.get("name"))).toList());
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    private void change(String admin, String id, HttpMethod method, List<Map<String, Object>> roles) {
        if (roles.isEmpty()) return;
        http.method(method).uri("/admin/realms/campusride/users/{id}/role-mappings/realm", id)
                .headers(h -> h.setBearerAuth(admin)).contentType(MediaType.APPLICATION_JSON)
                .body(roles).retrieve().toBodilessEntity();
    }

    private Map<String, Object> find(String admin, String email) {
        var users = http.get().uri("/admin/realms/campusride/users?exact=true&username={email}", email)
                .headers(h -> h.setBearerAuth(admin)).retrieve().body(LIST);
        return users == null || users.isEmpty() ? null : users.get(0);
    }

    private String adminToken() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", "campusride-services");
        form.add("client_secret", serviceSecret);
        return token(form);
    }

    private String token(LinkedMultiValueMap<String, String> form) {
        var body = http.post().uri("/realms/campusride/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(MAP);
        if (body == null || !(body.get("access_token") instanceof String token)) {
            throw new RestClientException("Reponse Keycloak sans jeton");
        }
        return token;
    }

    private static RemoteException unavailable(Exception ex) {
        log.warn("Keycloak : {}", ex.getClass().getSimpleName());
        return RemoteException.unavailable("keycloak", ex);
    }
}
