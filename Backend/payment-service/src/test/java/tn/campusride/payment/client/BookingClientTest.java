package tn.campusride.payment.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tn.campusride.payment.exception.BookingNotFoundException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Tests unitaires pour {@link BookingClient}.
 *
 * <p>On mock la chaîne RestClient (get → uri → retrieve → body) pour simuler
 * les différentes réponses de booking-service sans aucune connexion réseau.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("BookingClient — appels vers booking-service")
class BookingClientTest {

    @Mock private RestClient.Builder restClientBuilder;
    @Mock private RestClient restClient;
    @Mock private RestClient.RequestHeadersUriSpec<?> uriSpec;
    @Mock private RestClient.RequestHeadersSpec<?> headersSpec;
    @Mock private RestClient.ResponseSpec responseSpec;

    private BookingClient bookingClient;

    private static final Long BOOKING_ID = 101L;
    private static final BookingClientResponse VALID_RESPONSE = new BookingClientResponse(
            BOOKING_ID, 2L, 55L, new BigDecimal("15.00"), "CONFIRMED", true, false, false);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        // Stubber la chaîne builder → restClient → get → uri → retrieve → body
        when(restClientBuilder.baseUrl("http://booking-service")).thenReturn(restClientBuilder);
        when(restClientBuilder.build()).thenReturn(restClient);

        bookingClient = new BookingClient(restClientBuilder);

        when(restClient.get()).thenReturn((RestClient.RequestHeadersUriSpec) uriSpec);
        when(uriSpec.uri(eq("/internal/bookings/{id}"), eq(BOOKING_ID)))
                .thenReturn((RestClient.RequestHeadersSpec) headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
    }

    @Test
    @DisplayName("getBooking — réponse 200 valide → retourne BookingClientResponse")
    void getBooking_valid_returnsResponse() {
        when(responseSpec.body(BookingClientResponse.class)).thenReturn(VALID_RESPONSE);

        BookingClientResponse result = bookingClient.getBooking(BOOKING_ID);

        assertThat(result).isNotNull();
        assertThat(result.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(result.status()).isEqualTo("CONFIRMED");
        assertThat(result.amount()).isEqualByComparingTo("15.00");
        assertThat(result.paid()).isFalse();
        assertThat(result.cancelled()).isFalse();
        assertThat(result.refundable()).isTrue();
    }

    @Test
    @DisplayName("getBooking — réponse null → BookingNotFoundException")
    void getBooking_nullBody_throwsBookingNotFound() {
        when(responseSpec.body(BookingClientResponse.class)).thenReturn(null);

        assertThatThrownBy(() -> bookingClient.getBooking(BOOKING_ID))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining("101");
    }

    @Test
    @DisplayName("getBooking — 404 de booking-service → BookingNotFoundException")
    void getBooking_404_throwsBookingNotFound() {
        when(responseSpec.body(BookingClientResponse.class))
                .thenThrow(HttpClientErrorException.NotFound.class);

        assertThatThrownBy(() -> bookingClient.getBooking(BOOKING_ID))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining("101");
    }

    @Test
    @DisplayName("getBooking — timeout / connexion refusée → RuntimeException explicite")
    void getBooking_timeout_throwsRuntimeException() {
        when(responseSpec.body(BookingClientResponse.class))
                .thenThrow(new ResourceAccessException("Connection refused"));

        assertThatThrownBy(() -> bookingClient.getBooking(BOOKING_ID))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("booking-service")
                .hasMessageContaining("101");
    }

    @Test
    @DisplayName("getBooking — erreur 500 → RuntimeException avec code HTTP")
    void getBooking_500_throwsRuntimeException() {
        when(responseSpec.body(BookingClientResponse.class))
                .thenThrow(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error",
                        org.springframework.http.HttpHeaders.EMPTY,
                        new byte[0], null));

        assertThatThrownBy(() -> bookingClient.getBooking(BOOKING_ID))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("500");
    }
}
