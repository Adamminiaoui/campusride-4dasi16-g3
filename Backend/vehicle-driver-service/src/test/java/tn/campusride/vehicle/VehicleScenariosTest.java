package tn.campusride.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.campusride.vehicle.client.*;
import tn.campusride.vehicle.events.VehicleEventsListener;

@SpringBootTest
@AutoConfigureMockMvc
class VehicleScenariosTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired VehicleEventsListener listener;
    @MockitoBean UserServiceClient users;
    @MockitoBean RideServiceClient rides;

    private static RequestPostProcessor as(long id, String role) {
        return jwt().jwt(j -> j.claim("uid", id)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private long vehicle(long driver, String plate) throws Exception {
        when(users.getUser(any())).thenReturn(new UserProfile(driver, "A", "B", "ACTIVE", List.of("PASSENGER"), 1L));
        // driverId et status du corps doivent etre ignores.
        mvc.perform(post("/api/vehicles").with(as(driver, "PASSENGER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"driverId\":999,\"status\":\"VERIFIED\",\"brand\":\"Kia\",\"model\":\"Rio\",\"plate\":\"" + plate
                        + "\",\"seats\":4,\"color\":\"Gris\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.driverId").value(driver))
                .andExpect(jsonPath("$.status").value("PENDING"));
        return db.queryForObject("SELECT id FROM vehicles WHERE plate=?", Long.class, plate);
    }

    private static Message event(String type, String fields) {
        return new Message(("{\"type\":\"" + type + "\",\"version\":1,\"eventId\":\"" + UUID.randomUUID()
                + "\",\"occurredAt\":\"2026-12-01T10:00:00Z\"," + fields + "}").getBytes());
    }

    private void validity(long id, long driver, boolean expected) throws Exception {
        mvc.perform(get("/internal/vehicles/{id}/validity?driverId={d}", id, driver).header("X-Internal-Key", "test-key"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(expected));
    }

    @Test
    void verification_suspension_reactivation() throws Exception {
        long id = vehicle(20, "TU-20");
        long request = db.queryForObject("SELECT id FROM verification_requests WHERE vehicle_id=?", Long.class, id);
        validity(id, 20, false);
        String ok = "{\"status\":\"VERIFIED\"}";
        mvc.perform(put("/api/admin/verifications/" + request).with(as(20, "DRIVER")).contentType(MediaType.APPLICATION_JSON)
                .content(ok)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/verifications/" + request).with(as(3, "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(ok)).andExpect(status().isOk());
        verify(users).assignDriverRole(20L);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE routing_key='vehicle.verified.v1'", Integer.class));
        validity(id, 20, true);
        validity(id, 21, false);

        listener.disabled(event("UserDisabled", "\"userId\":20,\"accountVersion\":2"));
        validity(id, 20, false);
        listener.reactivated(event("UserReactivated", "\"userId\":20,\"accountVersion\":3"));
        listener.disabled(event("UserDisabled", "\"userId\":20,\"accountVersion\":2"));   // en retard : ignore
        validity(id, 20, true);
    }

    @Test
    void entretien_apresDixTrajets_etDoublonIgnore() throws Exception {
        long id = vehicle(30, "TU-30");
        Message first = event("RideCompleted", "\"vehicleId\":" + id);
        listener.rideCompleted(first);
        listener.rideCompleted(first);
        assertEquals(1, db.queryForObject("SELECT completed_rides FROM vehicles WHERE id=?", Integer.class, id));
        for (int i = 0; i < 9; i++) listener.rideCompleted(event("RideCompleted", "\"vehicleId\":" + id));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE routing_key='vehicle.maintenance.due.v1'", Integer.class));
    }

    @Test
    void acces_documents_suppression() throws Exception {
        long id = vehicle(40, "TU-40");
        mvc.perform(get("/api/vehicles/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/vehicles/" + id).with(as(41, "DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/vehicles").with(as(41, "DRIVER"))).andExpect(status().isForbidden());
        var pdf = new MockMultipartFile("file", "../../x.pdf", "application/pdf", "%PDF-1.4".getBytes());
        var script = new MockMultipartFile("file", "x.pdf", "application/pdf", "<script>".getBytes());
        mvc.perform(multipart("/api/vehicles/" + id + "/documents").file(pdf).param("type", "INSURANCE").with(as(40, "DRIVER")))
                .andExpect(status().isCreated());
        mvc.perform(multipart("/api/vehicles/" + id + "/documents").file(script).param("type", "INSURANCE").with(as(40, "DRIVER")))
                .andExpect(status().isBadRequest());
        when(rides.hasActiveRide(id)).thenReturn(true);
        mvc.perform(delete("/api/vehicles/" + id).with(as(40, "DRIVER"))).andExpect(status().isConflict());
        when(rides.hasActiveRide(id)).thenReturn(false);
        mvc.perform(delete("/api/vehicles/" + id).with(as(40, "DRIVER"))).andExpect(status().isNoContent());
    }
}
