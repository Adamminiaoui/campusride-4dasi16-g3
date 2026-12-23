package tn.campusride.booking;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.campusride.booking.client.payment.*;
import tn.campusride.booking.client.ride.*;
import tn.campusride.booking.entity.*;
import tn.campusride.booking.events.BookingEventsListener;
import tn.campusride.booking.repository.BookingRepository;

/** B-S1, B-S2, B-B2, B-A1, B-A2, B-A3 : vraie base (H2) et vraie securite ; Ride et Payment simules, User en HTTP. */
@SpringBootTest(properties = {"spring.config.import=", "spring.datasource.url=jdbc:h2:mem:booking-scenarios;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop", "booking.internal-key=test-key", "server.address="})
@ActiveProfiles("crud")
@AutoConfigureMockMvc
class BookingScenariosTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired BookingRepository bookings;
    @Autowired BookingEventsListener listener;
    @MockitoBean RideClient rides;
    @MockitoBean PaymentClient payments;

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
        for (String name : List.of("user-service")) {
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

    @BeforeEach void setUp() { REMOTE.clear(); }

    private long booking(long ride, long passenger, LocalDateTime departure) {
        Booking b = new Booking();
        b.setRideId(ride); b.setDriverId(4L); b.setPassengerId(passenger); b.setSeats(2);
        b.setTotalPrice(new java.math.BigDecimal("10.00")); b.setStatus(BookingStatus.CONFIRMED);
        b.setPaymentStatus("PAID"); b.setCreatedAt(LocalDateTime.now()); b.setDepartureTime(departure);
        return bookings.save(b).getId();
    }

    private String field(long id, String column) {
        return db.queryForObject("SELECT " + column + " FROM bookings WHERE id=?", String.class, id);
    }

    @Test
    void passagersDuTrajet_conducteurSeulement() throws Exception {
        booking(100, 7, LocalDateTime.now().plusDays(1));
        REMOTE.put("/internal/users/7/contact", "{\"id\":7,\"fullName\":\"Ines T\",\"email\":\"i@test.tn\",\"status\":\"ACTIVE\"}");
        mvc.perform(get("/api/bookings/ride/100")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/bookings/ride/100").with(as(5, "DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/bookings/ride/100").with(as(4, "DRIVER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.passengers[0].contact.fullName").value("Ines T"));
    }

    @Test
    void annulationParLePassager() throws Exception {
        long id = booking(101, 7, LocalDateTime.now().plusDays(1));
        mvc.perform(delete("/api/bookings/" + id).with(as(8, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/bookings/" + id).with(as(7, "PASSENGER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED")).andExpect(jsonPath("$.refund").value("REFUNDED"));
        verify(rides).releaseSeats(101L, 2);
        verify(payments).refund(id, "PASSENGER_CANCELLED");
        mvc.perform(delete("/api/bookings/" + id).with(as(7, "PASSENGER"))).andExpect(status().isConflict());
        verify(payments, times(1)).refund(any(), any());

        long late = booking(102, 7, LocalDateTime.now().plusMinutes(90));
        mvc.perform(delete("/api/bookings/" + late).with(as(7, "PASSENGER"))).andExpect(status().isConflict());
    }

    @Test
    void annulation_quandRideEtPaymentSontEnPanne() throws Exception {
        long id = booking(103, 7, LocalDateTime.now().plusDays(1));
        doThrow(new RideException(RideException.Reason.UNAVAILABLE, "x")).when(rides).releaseSeats(any(), anyInt());
        when(payments.refund(any(), any())).thenThrow(new PaymentException(PaymentException.Reason.UNAVAILABLE, "x"));
        mvc.perform(delete("/api/bookings/" + id).with(as(7, "PASSENGER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.refund").value("PENDING")).andExpect(jsonPath("$.seatsReleased").value(false));
        String sent = db.queryForObject("SELECT payload FROM outbox_events WHERE routing_key='booking.cancelled.v1' "
                + "AND payload LIKE '%\"bookingId\":" + id + ",%'", String.class);
        assertTrue(sent.contains("\"releaseSeats\":true"));
    }

    @Test
    void clotureDuTrajet() throws Exception {
        long id = booking(104, 7, LocalDateTime.now().minusHours(3));
        when(rides.get(104L)).thenReturn(new RideInfo(104L, 4L, java.math.BigDecimal.TEN, 4, 2, LocalDateTime.now().minusHours(3), "PUBLISHED"));
        int before = events("booking.completed.v1");
        mvc.perform(post("/api/bookings/ride/104/complete-ride").with(as(5, "DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/bookings/ride/104/complete-ride").with(as(4, "DRIVER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.completedBookings").value(1));
        mvc.perform(post("/api/bookings/ride/104/complete-ride").with(as(4, "DRIVER")))
                .andExpect(jsonPath("$.completedBookings").value(0));
        assertEquals("COMPLETED", field(id, "status"));
        assertEquals(before + 1, events("booking.completed.v1"));
    }

    @Test
    void evenementsRecus() {
        long id = booking(105, 7, LocalDateTime.now().plusDays(1));
        int before = events("booking.cancelled.v1");
        Message cancelled = event("RideCancelled", "\"rideId\":105,\"driverId\":4");
        listener.rideCancelled(cancelled);
        listener.rideCancelled(cancelled);
        assertEquals("CANCELLED", field(id, "status"));
        assertEquals(before + 1, events("booking.cancelled.v1"));

        long future = booking(106, 9, LocalDateTime.now().plusDays(1)), past = booking(107, 9, LocalDateTime.now().minusHours(1));
        listener.userDisabled(event("UserDisabled", "\"userId\":9"));
        assertEquals("CANCELLED", field(future, "status"));
        assertEquals("CONFIRMED", field(past, "status"));

        listener.refunded(event("PaymentRefunded", "\"bookingId\":" + id));
        listener.paid(event("PaymentCompleted", "\"bookingId\":" + id));   // recu en retard
        assertEquals("REFUNDED", field(id, "payment_status"));
    }

    @Test
    void departImminent_fermeLAnnulation() throws Exception {
        long id = booking(108, 7, LocalDateTime.now().plusHours(5));
        listener.departingSoon(event("RideDepartingSoon", "\"rideId\":108"));
        mvc.perform(delete("/api/bookings/" + id).with(as(7, "PASSENGER"))).andExpect(status().isConflict());
    }

    @Test
    void lecturesInternes_etDevReserveAuxAdministrateurs() throws Exception {
        booking(109, 70, LocalDateTime.now().plusDays(1));
        mvc.perform(get("/internal/bookings/active?userId=70")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/bookings/active?userId=70").header("X-Internal-Key", "test-key"))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/internal/bookings/ride/109/count").header("X-Internal-Key", "test-key"))
                .andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.seats").value(2));
        mvc.perform(get("/dev/bookings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/dev/bookings").with(as(7, "PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/dev/bookings").with(as(3, "ADMIN"))).andExpect(status().isOk());
    }
}
