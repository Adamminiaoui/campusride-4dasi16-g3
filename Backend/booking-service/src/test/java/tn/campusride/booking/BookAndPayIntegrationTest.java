package tn.campusride.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tn.campusride.booking.client.payment.PaymentClient;
import tn.campusride.booking.client.payment.PaymentCommand;
import tn.campusride.booking.client.payment.PaymentException;
import tn.campusride.booking.client.payment.PaymentInfo;
import tn.campusride.booking.client.ride.StubRideClient;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.entity.BookingStatusHistory;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.booking.repository.BookingStatusHistoryRepository;

/** B-B1 over real HTTP: JWT check, Ride rules (fake Ride), Payment outcomes (simulated Payment) and compensation. */
@ActiveProfiles("crud")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:book-and-pay-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.config.import=",
    "server.address=127.0.0.1",
    "eureka.client.enabled=false",
    "spring.cloud.discovery.enabled=false",
    "booking.internal-key=test-internal-key",
    "booking.jwt.secret=" + BookAndPayIntegrationTest.SECRET,
    "booking.ride.client=stub"
})
class BookAndPayIntegrationTest {
    static final String SECRET = "test-secret-for-booking-jwt-checks-0123456789-abcdefghijklmnopqrstuvwxyz";
    private static final long PASSENGER = 1, DRIVER = 4;
    private static final String VALID_CARD = "4242424242424242";
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired BookingRepository bookings;
    @Autowired BookingStatusHistoryRepository histories;
    @Autowired StubRideClient rides;
    @MockitoBean PaymentClient payments;

    @BeforeEach
    void reset() {
        histories.deleteAll();
        bookings.deleteAll();
        rides.reset();
    }

    @Test
    void refusesMissingForgedAndExpiredTokens() throws Exception {
        String body = body(2, 1, VALID_CARD);
        assertThat(post(body, null).statusCode()).isEqualTo(401);
        assertThat(post(body, "Bearer not.a.jwt").statusCode()).isEqualTo(401);
        String forged = Jwts.builder().claim("userId", PASSENGER).setExpiration(inMinutes(30))
            .signWith(Keys.hmacShaKeyFor("another-secret-another-secret-another-secret-0123".getBytes(StandardCharsets.UTF_8)))
            .compact();
        assertThat(post(body, "Bearer " + forged).statusCode()).isEqualTo(401);
        assertThat(post(body, "Bearer " + token(Map.of("userId", PASSENGER), inMinutes(-5))).statusCode()).isEqualTo(401);
        assertThat(post(body, "Bearer " + token(Map.of("userId", PASSENGER), null)).statusCode()).isEqualTo(401);
        assertThat(bookings.count()).isZero();
        verifyNoInteractions(payments);
    }

    @Test
    void validCardConfirmsTheBookingAtRidesPrice() throws Exception {
        when(payments.pay(any())).thenAnswer(call -> paid(call.getArgument(0)));

        HttpResponse<String> response = post(body(2, 2, VALID_CARD), bearer(PASSENGER));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"status\":\"CONFIRMED\"", "\"passengerId\":1", "\"driverId\":4",
            "\"totalPrice\":10.00", "\"cardLast4\":\"4242\"").doesNotContain(VALID_CARD);
        ArgumentCaptor<PaymentCommand> sent = ArgumentCaptor.forClass(PaymentCommand.class);
        verify(payments).pay(sent.capture());
        assertThat(sent.getValue().userId()).isEqualTo(PASSENGER);
        assertThat(sent.getValue().rideId()).isEqualTo(2L);
        assertThat(sent.getValue().amount()).isEqualByComparingTo("10.00");
        Booking booking = bookings.findAll().get(0);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(statuses(booking)).containsExactly(BookingStatus.PENDING, BookingStatus.CONFIRMED);
        assertThat(rides.get(2L).availableSeats()).isEqualTo(8);
    }

    @Test
    void identityComesFromTheTokenWhateverTheClaimName() throws Exception {
        when(payments.pay(any())).thenAnswer(call -> paid(call.getArgument(0)));

        HttpResponse<String> response = post(body(2, 1, VALID_CARD),
            "Bearer " + token(Map.of("sub", "7", "roles", List.of("ROLE_PASSENGER")), inMinutes(30)));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(bookings.findAll().get(0).getPassengerId()).isEqualTo(7L);
    }

    @Test
    void aPassengerIdInTheBodyIsRejected() throws Exception {
        String body = "{\"rideId\":2,\"seats\":1,\"cardNumber\":\"" + VALID_CARD + "\",\"passengerId\":99}";
        assertThat(post(body, bearer(PASSENGER)).statusCode()).isEqualTo(400);
        verifyNoInteractions(payments);
    }

    @Test
    void refusedCardGivesTheSeatsBackAndCancels() throws Exception {
        when(payments.pay(any())).thenThrow(new PaymentException(PaymentException.Reason.DECLINED, "Paiement refuse"));

        HttpResponse<String> response = post(body(2, 2, "4000000000000002"), bearer(PASSENGER));

        assertThat(response.statusCode()).isEqualTo(402);
        assertThat(response.body()).contains("\"status\":402");
        Booking booking = bookings.findAll().get(0);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(statuses(booking)).containsExactly(BookingStatus.PENDING, BookingStatus.CANCELLED);
        assertThat(rides.get(2L).availableSeats()).isEqualTo(10);
    }

    @Test
    void paymentDownGives503AndNothingIsKept() throws Exception {
        when(payments.pay(any())).thenThrow(new PaymentException(PaymentException.Reason.UNAVAILABLE, "indisponible"));

        assertThat(post(body(2, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(503);
        assertThat(bookings.findAll().get(0).getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(rides.get(2L).availableSeats()).isEqualTo(10);
    }

    @Test
    void uncertainPaymentKeepsTheBookingAndItsSeats() throws Exception {
        when(payments.pay(any())).thenThrow(new PaymentException(PaymentException.Reason.UNCERTAIN, "inconnu"));

        assertThat(post(body(2, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(503);
        assertThat(bookings.findAll().get(0).getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(rides.get(2L).availableSeats()).isEqualTo(9);
    }

    @Test
    void rideRulesAreCheckedBeforeAnyPayment() throws Exception {
        assertThat(post(body(99, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(404);  // unknown ride
        assertThat(post(body(3, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(409);   // already departed
        assertThat(post(body(5, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(409);   // cancelled ride
        assertThat(post(body(2, 1, VALID_CARD), bearer(DRIVER)).statusCode()).isEqualTo(409);      // own ride
        assertThat(bookings.count()).isZero();
        assertThat(post(body(4, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(409);   // full
        assertThat(bookings.findAll().get(0).getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verifyNoInteractions(payments);
    }

    @Test
    void secondActiveBookingOnTheSameRideIsRefused() throws Exception {
        when(payments.pay(any())).thenAnswer(call -> paid(call.getArgument(0)));
        assertThat(post(body(2, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(201);

        assertThat(post(body(2, 1, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(409);
        verify(payments, times(1)).pay(any());
    }

    @Test
    void invalidBodiesAreRejected() throws Exception {
        assertThat(post(body(2, 0, VALID_CARD), bearer(PASSENGER)).statusCode()).isEqualTo(400);
        assertThat(post(body(2, 1, "12ab"), bearer(PASSENGER)).statusCode()).isEqualTo(400);
        assertThat(post("{\"rideId\":2,\"seats\":1}", bearer(PASSENGER)).statusCode()).isEqualTo(400);
        verifyNoInteractions(payments);
    }

    private static PaymentInfo paid(PaymentCommand command) {
        return new PaymentInfo(31L, command.bookingId(), command.userId(), command.amount(), "4242", "COMPLETED", "2026-12-15T10:00:00");
    }

    private List<BookingStatus> statuses(Booking booking) {
        return histories.findByBookingIdOrderByChangedAtAscIdAsc(booking.getId()).stream()
            .map(BookingStatusHistory::getNewStatus).toList();
    }

    private static String body(long rideId, int seats, String card) {
        return "{\"rideId\":" + rideId + ",\"seats\":" + seats + ",\"cardNumber\":\"" + card + "\"}";
    }

    private static String bearer(long userId) {
        return "Bearer " + token(Map.of("userId", userId, "roles", List.of("PASSENGER")), inMinutes(30));
    }

    private static String token(Map<String, Object> claims, Date expiration) {
        var builder = Jwts.builder().setClaims(claims).setIssuedAt(new Date());
        if (expiration != null) builder.setExpiration(expiration);
        return builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS512).compact();
    }

    private static Date inMinutes(int minutes) {
        return new Date(System.currentTimeMillis() + minutes * 60_000L);
    }

    private HttpResponse<String> post(String json, String authorization) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/bookings"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json));
        if (authorization != null) request.header("Authorization", authorization);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
