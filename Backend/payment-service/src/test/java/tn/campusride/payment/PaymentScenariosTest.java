package tn.campusride.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.*;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.campusride.payment.events.PaymentEventsListener;

/** Contexte complet : vraie base (H2), vraie securite, faux partenaires en HTTP. */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentScenariosTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired PaymentEventsListener listener;

    /** Faux partenaires en vrai HTTP : chemin (sans parametres) vers reponse JSON. Absent = 404. */
    static final Map<String, String> REMOTE = new ConcurrentHashMap<>();
    static final HttpServer SERVER = start();

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String json = "test-key".equals(exchange.getRequestHeaders().getFirst("X-Internal-Key"))
                        ? REMOTE.get(exchange.getRequestURI().getPath()) : null;
                byte[] body = (json == null ? "{}" : json).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(json == null ? 404 : 200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (java.io.IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @AfterAll static void stop() { SERVER.stop(0); }

    @DynamicPropertySource
    static void partners(DynamicPropertyRegistry registry) {
        for (String name : List.of("user-service", "booking-service", "ride-service")) {
            registry.add("spring.cloud.discovery.client.simple.instances." + name + "[0].uri",
                    () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
        }
    }

    private static RequestPostProcessor as(long id, String role) {
        return jwt().jwt(j -> j.claim("uid", id)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static Message event(String type, String fields) {
        return new Message(("{\"type\":\"" + type + "\",\"version\":1,\"eventId\":\"" + UUID.randomUUID()
                + "\",\"occurredAt\":\"2026-12-01T10:00:00Z\"," + fields + "}").getBytes(StandardCharsets.UTF_8));
    }

    private int events(String key) {
        return db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE routing_key=?", Integer.class, key);
    }

    @BeforeEach
    void setUp() {
        REMOTE.clear();
        REMOTE.put("/internal/users/2", "{\"id\":2,\"firstName\":\"Amine\",\"lastName\":\"B\",\"status\":\"ACTIVE\"}");
    }

    private org.springframework.test.web.servlet.ResultActions pay(long booking, long user, String card) throws Exception {
        return mvc.perform(post("/internal/payments").header("X-Internal-Key", "test-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookingId\":" + booking + ",\"userId\":" + user + ",\"rideId\":9,\"amount\":15.00,\"cardNumber\":\"" + card + "\"}"));
    }

    private long paymentOf(long booking) { return db.queryForObject("SELECT id FROM payments WHERE booking_id=?", Long.class, booking); }

    @Test
    void paiement_sansRappelerBooking() throws Exception {
        int before = events("payment.completed.v1");
        pay(1, 2, "4000000000000002").andExpect(status().isPaymentRequired());
        pay(1, 2, "4242424242424242").andExpect(status().isCreated());
        pay(1, 2, "4242424242424242").andExpect(status().isConflict());
        pay(2, 77, "4242424242424242").andExpect(status().isNotFound());
        REMOTE.put("/internal/users/3", "{\"id\":3,\"status\":\"DISABLED\"}");
        pay(2, 3, "4242424242424242").andExpect(status().isForbidden());
        assertEquals(before + 1, events("payment.completed.v1"));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE payload LIKE '%4242%'", Integer.class));
    }

    @Test
    void annulation_rembourseUneSeuleFois_etIgnoreLesNonPayees() throws Exception {
        pay(10, 2, "4242424242424242").andExpect(status().isCreated());
        int before = events("payment.refunded.v1");
        listener.bookingCancelled(event("BookingCancelled", "\"bookingId\":10,\"reason\":\"RIDE_CANCELLED\""));
        listener.bookingCancelled(event("BookingCancelled", "\"bookingId\":10,\"reason\":\"RIDE_CANCELLED\""));
        listener.bookingCancelled(event("BookingCancelled", "\"bookingId\":999,\"reason\":\"RIDE_CANCELLED\""));
        assertEquals(before + 1, events("payment.refunded.v1"));
        mvc.perform(post("/internal/payments/refund").header("X-Internal-Key", "test-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookingId\":10}")).andExpect(jsonPath("$.alreadyRefunded").value(true));
    }

    @Test
    void gains_puisRemboursementAdministrateur() throws Exception {
        pay(20, 2, "4242424242424242").andExpect(status().isCreated());
        String completed = "\"bookingId\":20,\"rideId\":9,\"driverId\":80";
        listener.bookingCompleted(event("BookingCompleted", completed));
        listener.bookingCompleted(event("BookingCompleted", completed));
        REMOTE.put("/internal/rides/stats", "{\"driverId\":80,\"active\":1,\"completed\":1,\"cancelled\":0}");
        mvc.perform(get("/api/payments/driver/earnings").with(as(80, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/payments/driver/earnings").with(as(80, "DRIVER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(15.0)).andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.rides.completed").value(1));

        String url = "/api/admin/payments/" + paymentOf(20) + "/refund", reason = "{\"reason\":\"Litige\"}";
        REMOTE.put("/internal/bookings/20", "{\"id\":20,\"status\":\"CONFIRMED\"}");
        mvc.perform(post(url).with(as(2, "PASSENGER")).contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(as(3, "ADMIN")).contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isConflict());
        REMOTE.put("/internal/bookings/20", "{\"id\":20,\"status\":\"COMPLETED\"}");
        mvc.perform(post(url).with(as(3, "ADMIN")).contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isOk());
        mvc.perform(get("/api/payments/driver/earnings").with(as(80, "DRIVER"))).andExpect(jsonPath("$.total").value(0));
        assertEquals("admin:3", db.queryForObject("SELECT refunded_by FROM refunds WHERE payment_id=?", String.class, paymentOf(20)));
    }

    @Test
    void rapport_etDroits() throws Exception {
        pay(30, 2, "4242424242424242").andExpect(status().isCreated());
        REMOTE.put("/internal/bookings/stats", "{\"CONFIRMED\":4}");
        REMOTE.put("/internal/rides", "[{\"id\":9,\"departureCity\":\"Tunis\",\"destinationCity\":\"Sfax\"}]");
        String url = "/api/admin/payments/report?from=" + LocalDate.now() + "&to=" + LocalDate.now();
        mvc.perform(get(url).with(as(3, "ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.topPayers[0].name").value("Amine B"))
                .andExpect(jsonPath("$.topRides[0].route").value("Tunis - Sfax"))
                .andExpect(jsonPath("$.bookings.CONFIRMED").value(4));
        mvc.perform(get(url).with(as(2, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/payments").with(as(2, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/payments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/payments/mine").with(as(2, "PASSENGER"))).andExpect(status().isOk());
        mvc.perform(get("/internal/payments/summary?userId=2")).andExpect(status().isUnauthorized());
    }
}
