package tn.userservice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.campusride.common.error.RemoteException;
import tn.userservice.events.ReviewEventsListener;
import tn.userservice.identity.KeycloakClient;
import tn.userservice.service.ProfileService;

@SpringBootTest
@AutoConfigureMockMvc
class UserScenariosTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ReviewEventsListener listener;
    @MockitoBean KeycloakClient keycloak;

    private static RequestPostProcessor as(long id, String role) {
        return jwt().jwt(j -> j.claim("uid", id)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private int events(String key) {
        return db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE routing_key = ?", Integer.class, key);
    }

    @Test
    void securite_401_403_cleInterne() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").with(as(1, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(as(3, "ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/internal/users/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/users/1").header("X-Internal-Key", "test-key")).andExpect(status().isOk());
        mvc.perform(get("/api/universities")).andExpect(status().isOk());
        mvc.perform(post("/api/universities").with(as(1, "PASSENGER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\",\"city\":\"Y\"}")).andExpect(status().isForbidden());
    }

    @Test
    void inscription_publieUserRegistered_etAnnuleSiKeycloakEnPanne() throws Exception {
        String body = "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"%s\",\"password\":\"abcdefgh1\",\"universityId\":1}";
        int before = events("user.registered.v1");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body.formatted("ok@test.tn")))
                .andExpect(status().isCreated());
        assertEquals(before + 1, events("user.registered.v1"));

        doThrow(RemoteException.unavailable("keycloak", null)).when(keycloak)
                .createUser(anyLong(), eq("ko@test.tn"), any(), any(), any(), any());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body.formatted("ko@test.tn")))
                .andExpect(status().isServiceUnavailable());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM users WHERE email='ko@test.tn'", Integer.class));
        assertEquals(before + 1, events("user.registered.v1"));
    }

    @Test
    void troisAvertissements_desactivent_uneSeuleFois() throws Exception {
        int before = events("user.disabled.v1");
        for (int report : new int[] {11, 11, 12, 13, 13}) {
            mvc.perform(post("/internal/users/5/warnings").header("X-Internal-Key", "test-key")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"reportId\":" + report + ",\"reason\":\"insulte\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/internal/users/5").header("X-Internal-Key", "test-key")).andExpect(jsonPath("$.status").value("DISABLED"));
        assertEquals(before + 1, events("user.disabled.v1"));
    }

    @Test
    void reputation_idempotente_etProfilPartielSiReviewAbsent() throws Exception {
        String event = "{\"type\":\"ReputationUpdated\",\"version\":1,\"eventId\":\"%s\",\"userId\":2,\"newAverage\":4.5,"
                + "\"reviewCount\":4,\"occurredAt\":\"2026-12-01T10:00:00Z\",\"reputationVersion\":%d}";
        Message message = new Message(event.formatted("11111111-1111-1111-1111-111111111111", 2).getBytes());
        listener.reputation(message);
        listener.reputation(message);
        mvc.perform(get("/api/users/2/trust-profile").with(as(1, "PASSENGER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.trustLevel").value("TRUSTED"))
                .andExpect(jsonPath("$.unavailableSections[0]").value("review"));
    }

    @Test
    void fermeture_refuseeSiVerificationImpossible() throws Exception {
        mvc.perform(delete("/api/users/me").with(as(1, "PASSENGER"))).andExpect(status().isServiceUnavailable());
    }

    @Test
    void niveaux() {
        assertEquals("NEW", ProfileService.level(new BigDecimal("5"), 2));
        assertEquals("TRUSTED", ProfileService.level(new BigDecimal("4.0"), 3));
        assertEquals("TRUSTED", ProfileService.level(new BigDecimal("4.9"), 9));
        assertEquals("TOP", ProfileService.level(new BigDecimal("4.7"), 10));
        assertEquals("STANDARD", ProfileService.level(new BigDecimal("3.9"), 20));
    }
}
