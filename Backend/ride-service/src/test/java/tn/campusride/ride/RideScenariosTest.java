package tn.campusride.ride;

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
import tn.campusride.ride.client.VehicleClient;
import tn.campusride.ride.client.VehicleValidity;
import tn.campusride.ride.events.RideJobs;

@SpringBootTest(properties = {"spring.config.import=", "spring.datasource.url=jdbc:h2:mem:ride-service;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop", "campusride.ride.departing-start-ms=3600000"})
@ActiveProfiles("crud")
@AutoConfigureMockMvc
class RideScenariosTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired RideJobs jobs;
    @MockitoBean VehicleClient vehicles;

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
        for (String name : List.of("review-service", "user-service", "booking-service")) {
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
        when(vehicles.checkValidity(any(), any())).thenReturn(new VehicleValidity(true, 4, "Kia", "Rio", "Gris"));
    }

    private static String body(LocalDateTime departure, String price, int seats) {
        return "{\"vehicleId\":1,\"departureCityId\":1,\"destinationCityId\":2,\"meetingPoint\":\"ESPRIT\",\"departureTime\":\""
                + departure.withNano(0) + "\",\"pricePerSeat\":" + price + ",\"totalSeats\":" + seats + "}";
    }

    private long publish(long driver, int inHours, String price) throws Exception {
        mvc.perform(post("/api/rides").with(as(driver, "DRIVER")).contentType(MediaType.APPLICATION_JSON)
                .content(body(LocalDateTime.now().plusHours(inHours), price, 3))).andExpect(status().isCreated());
        return db.queryForObject("SELECT MAX(id) FROM rides WHERE driver_id=?", Long.class, driver);
    }

    private String rideStatus(long id) { return db.queryForObject("SELECT status FROM rides WHERE id=?", String.class, id); }

    @Test
    void publication_droits_etEvenement() throws Exception {
        int before = events("ride.published.v1");
        String json = body(LocalDateTime.now().plusDays(1), "5.000", 3);
        mvc.perform(post("/api/rides").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/rides").with(as(50, "PASSENGER")).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        assertEquals(before, events("ride.published.v1"));
        publish(50, 24, "5.000");
        assertEquals(before + 1, events("ride.published.v1"));
        mvc.perform(get("/internal/rides/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/dev/cities").with(as(50, "PASSENGER"))).andExpect(status().isForbidden());
    }

    @Test
    void recherche_trieeParReputation_puisSansReview() throws Exception {
        long low = publish(61, 30, "4.000"), high = publish(62, 31, "9.000");
        REMOTE.put("/internal/reviews/reputation", "[{\"userId\":61,\"averageRating\":3.1,\"reviewCount\":4},"
                + "{\"userId\":62,\"averageRating\":4.8,\"reviewCount\":9}]");
        mvc.perform(get("/api/rides?sort=reputation&minReputation=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].ride.id").value(high)).andExpect(jsonPath("$.content[1].ride.id").value(low));
        mvc.perform(get("/api/rides?minReputation=4")).andExpect(jsonPath("$.content.length()").value(1));
        REMOTE.clear();
        mvc.perform(get("/api/rides?maxPrice=4")).andExpect(status().isOk())
                .andExpect(jsonPath("$.unavailableSections[0]").value("review"));
        mvc.perform(get("/api/rides?sort=x")).andExpect(status().isBadRequest());
    }

    @Test
    void ficheComplete_partielleSiUserAbsent() throws Exception {
        long id = publish(63, 40, "4.000");
        REMOTE.put("/internal/reviews/reputation/63", "{\"userId\":63,\"averageRating\":4.0,\"reviewCount\":3}");
        mvc.perform(get("/api/rides/" + id + "/full")).andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle.brand").value("Kia"))
                .andExpect(jsonPath("$.driverReputation.averageRating").value(4.0))
                .andExpect(jsonPath("$.unavailableSections[0]").value("user"));
    }

    @Test
    void modification_figeeAvecPassagers() throws Exception {
        long id = publish(64, 50, "4.000");
        String cheaper = body(LocalDateTime.now().plusHours(50), "3.000", 2);
        // Booking muet : on ne modifie pas a l'aveugle.
        mvc.perform(put("/api/rides/" + id).with(as(64, "DRIVER")).contentType(MediaType.APPLICATION_JSON).content(cheaper))
                .andExpect(status().isNotFound());
        REMOTE.put("/internal/bookings/ride/" + id + "/count", "{\"rideId\":" + id + ",\"count\":0,\"seats\":0}");
        mvc.perform(put("/api/rides/" + id).with(as(65, "DRIVER")).contentType(MediaType.APPLICATION_JSON).content(cheaper))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/rides/" + id).with(as(64, "DRIVER")).contentType(MediaType.APPLICATION_JSON).content(cheaper))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalSeats").value(2));
        REMOTE.put("/internal/bookings/ride/" + id + "/count", "{\"rideId\":" + id + ",\"count\":1,\"seats\":1}");
        mvc.perform(put("/api/rides/" + id).with(as(64, "DRIVER")).contentType(MediaType.APPLICATION_JSON)
                .content(body(LocalDateTime.now().plusHours(50), "8.000", 2))).andExpect(status().isConflict());
    }

    @Test
    void annulation_compteDesactive_etDepartAnnonceUneSeuleFois() throws Exception {
        long mine = publish(66, 60, "4.000");
        int cancelled = events("ride.cancelled.v1");
        mvc.perform(put("/api/rides/" + mine + "/cancel").with(as(67, "DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/rides/" + mine + "/cancel").with(as(66, "DRIVER"))).andExpect(status().isOk());
        mvc.perform(put("/api/rides/" + mine + "/cancel").with(as(66, "DRIVER"))).andExpect(status().isOk());
        assertEquals(cancelled + 1, events("ride.cancelled.v1"));

        long other = publish(68, 70, "4.000");
        jobs.userDisabled(event("UserDisabled", "\"userId\":68,\"accountVersion\":2"));
        assertEquals("CANCELLED", rideStatus(other));

        int soon = events("ride.departing.soon.v1");
        publish(69, 1, "4.000");
        jobs.announceDepartures();
        jobs.announceDepartures();
        assertEquals(soon + 1, events("ride.departing.soon.v1"));
    }

    @Test
    void placesRendues_seulementSiDemande() throws Exception {
        long id = publish(70, 80, "4.000");
        db.update("UPDATE rides SET available_seats=1 WHERE id=?", id);
        jobs.bookingCancelled(event("BookingCancelled", "\"rideId\":" + id + ",\"seats\":2,\"releaseSeats\":false"));
        assertEquals(1, db.queryForObject("SELECT available_seats FROM rides WHERE id=?", Integer.class, id));
        jobs.bookingCancelled(event("BookingCancelled", "\"rideId\":" + id + ",\"seats\":2,\"releaseSeats\":true"));
        assertEquals(3, db.queryForObject("SELECT available_seats FROM rides WHERE id=?", Integer.class, id));
    }
}
