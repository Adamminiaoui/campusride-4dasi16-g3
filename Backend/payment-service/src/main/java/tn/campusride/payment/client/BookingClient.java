package tn.campusride.payment.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tn.campusride.payment.exception.BookingNotFoundException;

/**
 * Client HTTP synchrone vers {@code booking-service} via Eureka ({@code http://booking-service}).
 *
 * <p>Ce client permet à payment-service de récupérer les informations d'une réservation
 * avant d'effectuer un paiement ou un remboursement. Il utilise la découverte de service
 * Eureka et le load balancing automatique fourni par Spring Cloud.</p>
 *
 * <p><strong>Architecture :</strong></p>
 * <ul>
 *   <li>Utilise {@code @LoadBalanced RestClient.Builder} pour la résolution Eureka</li>
 *   <li>Appelle l'endpoint interne {@code GET /internal/bookings/{id}}</li>
 *   <li>Timeout configuré : 2s connexion, 3s lecture (voir {@code RestClientConfig})</li>
 *   <li>Gère automatiquement les erreurs 404, 500 et timeouts</li>
 * </ul>
 *
 * <p><strong>Gestion des erreurs :</strong></p>
 * <ul>
 *   <li>404 → {@link BookingNotFoundException}</li>
 *   <li>500/timeout → {@link RuntimeException} avec message explicite</li>
 * </ul>
 *
 * @see BookingClientResponse
 * @see tn.campusride.payment.config.RestClientConfig
 */
@Component
public class BookingClient {

    private static final Logger log = LoggerFactory.getLogger(BookingClient.class);

    private final RestClient restClient;

    /**
     * Construit le client avec un {@code RestClient.Builder} load-balanced.
     *
     * @param loadBalancedRestClientBuilder builder configuré avec {@code @LoadBalanced}
     */
    public BookingClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder loadBalancedRestClientBuilder) {
        this.restClient = loadBalancedRestClientBuilder
                .baseUrl("http://booking-service")
                .build();
    }

    /**
     * Récupère une réservation depuis booking-service.
     *
     * <p>Appelle {@code GET http://booking-service/internal/bookings/{bookingId}}
     * via Eureka. Le load balancer sélectionne automatiquement une instance disponible.</p>
     *
     * <p><strong>Exemple de réponse attendue :</strong></p>
     * <pre>{@code
     * {
     *   "bookingId": 101,
     *   "userId": 2,
     *   "rideId": 55,
     *   "amount": 15.00,
     *   "status": "CONFIRMED",
     *   "refundable": true,
     *   "cancelled": false,
     *   "paid": false
     * }
     * }</pre>
     *
     * @param bookingId identifiant de la réservation à récupérer
     * @return réponse contenant les informations de la réservation
     * @throws BookingNotFoundException si la réservation n'existe pas (404)
     * @throws RuntimeException si booking-service est indisponible ou retourne une erreur 500
     */
    public BookingClientResponse getBooking(Long bookingId) {
        log.info("Appel synchrone booking-service pour vérifier la réservation {}", bookingId);

        try {
            BookingClientResponse response = restClient.get()
                    .uri("/internal/bookings/{id}", bookingId)
                    .retrieve()
                    .body(BookingClientResponse.class);

            if (response == null) {
                log.warn("booking-service a retourné une réponse null pour bookingId={}", bookingId);
                throw new BookingNotFoundException(bookingId);
            }

            log.info("Réservation {} récupérée : status={}, amount={}, paid={}", 
                    bookingId, response.status(), response.amount(), response.paid());
            return response;

        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Réservation {} introuvable dans booking-service (404)", bookingId);
            throw new BookingNotFoundException(bookingId);

        } catch (HttpClientErrorException ex) {
            log.error("Erreur HTTP {} lors de l'appel à booking-service pour bookingId={} : {}", 
                    ex.getStatusCode(), bookingId, ex.getMessage());
            throw new RuntimeException(
                    "booking-service a retourné une erreur " + ex.getStatusCode() 
                    + " pour la réservation " + bookingId, ex);

        } catch (ResourceAccessException ex) {
            log.error("Timeout ou erreur de connexion vers booking-service pour bookingId={} : {}", 
                    bookingId, ex.getMessage());
            throw new RuntimeException(
                    "Impossible de joindre booking-service pour vérifier la réservation " 
                    + bookingId + " (timeout ou service indisponible)", ex);

        } catch (Exception ex) {
            log.error("Erreur inattendue lors de l'appel à booking-service pour bookingId={}", 
                    bookingId, ex);
            throw new RuntimeException(
                    "Erreur lors de la communication avec booking-service pour la réservation " 
                    + bookingId, ex);
        }
    }
}
