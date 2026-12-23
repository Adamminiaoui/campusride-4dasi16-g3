package tn.campusride.booking.client.payment;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tn.campusride.booking.client.payment.PaymentException.Reason;

/**
 * Calls Payment's internal endpoints through Eureka (http://payment-service), with the X-Internal-Key header
 * and the 2 s / 3 s timeouts of the load-balanced builder.
 * <ul>
 *   <li>pay: POST /internal/payments (B-B1)</li>
 *   <li>refund: POST /internal/payments/refund (B-B2, B-A1, B-A2); safe to repeat</li>
 *   <li>findByBooking: GET /internal/payments/booking/{bookingId}</li>
 * </ul>
 */
@Component
public class PaymentClient {

    private static final Logger log = LoggerFactory.getLogger(PaymentClient.class);
    static final String KEY_HEADER = "X-Internal-Key";

    private final RestClient http;
    private final String internalKey;

    public PaymentClient(@LoadBalanced RestClient.Builder builder,
                         @Value("${booking.payment.base-url:http://payment-service}") String baseUrl,
                         @Value("${booking.internal-key:}") String internalKey) {
        this.http = builder.baseUrl(baseUrl).build();
        this.internalKey = internalKey;
    }

    /**
     * Charges a booking. Repeating the call for the same booking is safe: Payment answers 409 "already paid",
     * and the existing payment is returned.
     * If Payment does not answer properly (timeout, 5xx), the charge may still have gone through, so Booking
     * asks Payment before concluding: paid gives the payment, not paid gives UNAVAILABLE (nothing was charged),
     * and no answer gives UNCERTAIN. The caller must not undo the booking on UNCERTAIN.
     */
    public PaymentInfo pay(PaymentCommand command) {
        requireKey();
        Reply<PaymentInfo> reply;
        try {
            reply = exchange(http.post().uri("/internal/payments")
                    .contentType(MediaType.APPLICATION_JSON).body(command), PaymentInfo.class);
        } catch (RestClientException ex) {
            // Connexion refusee : la demande n'est jamais partie, donc rien n'a pu etre debite.
            if (neverSent(ex)) throw unavailable(ex);
            log.warn("Payment did not answer for booking {}: {}", command.bookingId(), ex.getMessage());
            return checkAfterFailure(command.bookingId());
        } catch (IllegalStateException ex) {
            // The load balancer found no Payment instance in Eureka: the request never left Booking.
            throw unavailable(ex);
        }

        switch (reply.status()) {
            case 200, 201 -> {
                if (reply.body() == null) return checkAfterFailure(command.bookingId());
                log.info("Booking {} paid: payment {} ({})", command.bookingId(), reply.body().id(), reply.body().status());
                return reply.body();
            }
            case 402 -> throw new PaymentException(Reason.DECLINED, "Paiement refuse par la banque. Aucun montant n'a ete preleve.");
            case 403 -> throw new PaymentException(Reason.USER_DISABLED, "Paiement refuse : le compte du passager est desactive.");
            case 404 -> throw new PaymentException(Reason.USER_NOT_FOUND, "Paiement refuse : passager inconnu du service de paiement.");
            case 409 -> {
                log.info("Booking {} was already paid: reusing the existing payment", command.bookingId());
                return findByBooking(command.bookingId())
                        .filter(PaymentInfo::isPaid)
                        .orElseThrow(() -> contractError("409 without a paid payment", command.bookingId()));
            }
            default -> {
                if (reply.status() >= 500) return checkAfterFailure(command.bookingId());
                throw contractError("unexpected status " + reply.status(), command.bookingId());
            }
        }
    }

    /** Refunds a booking. A repeated call returns 200 with alreadyRefunded=true; no payment at all gives NO_PAYMENT. */
    public RefundInfo refund(Long bookingId, String reason) {
        requireKey();
        Reply<RefundInfo> reply;
        try {
            reply = exchange(http.post().uri("/internal/payments/refund")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new RefundRequest(bookingId, reason)), RefundInfo.class);
        } catch (RestClientException | IllegalStateException ex) {
            // Refunds are safe to repeat, so the caller can simply retry later.
            throw unavailable(ex);
        }
        return switch (reply.status()) {
            case 200, 201 -> {
                if (reply.body() == null) throw contractError("refund without a body", bookingId);
                log.info("Booking {} refunded (alreadyRefunded={})", bookingId, reply.body().alreadyRefunded());
                yield reply.body();
            }
            case 404 -> throw new PaymentException(Reason.NO_PAYMENT, "Aucun paiement a rembourser pour cette reservation.");
            default -> throw contractError("unexpected refund status " + reply.status(), bookingId);
        };
    }

    /** The payment of a booking, or empty when the booking was never charged. */
    public Optional<PaymentInfo> findByBooking(Long bookingId) {
        requireKey();
        Reply<PaymentInfo> reply;
        try {
            reply = exchange(http.get().uri("/internal/payments/booking/{id}", bookingId), PaymentInfo.class);
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable(ex);
        }
        if (reply.status() == 404) return Optional.empty();
        if (reply.status() == 200 && reply.body() != null) return Optional.of(reply.body());
        throw contractError("unexpected lookup status " + reply.status(), bookingId);
    }

    private static boolean neverSent(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.net.ConnectException || cause instanceof java.net.http.HttpConnectTimeoutException) return true;
        }
        return false;
    }

    private PaymentInfo checkAfterFailure(Long bookingId) {
        Optional<PaymentInfo> existing;
        try {
            existing = findByBooking(bookingId);
        } catch (PaymentException ex) {
            log.error("Payment state of booking {} is unknown: the charge may have gone through", bookingId);
            throw new PaymentException(Reason.UNCERTAIN,
                    "Le service de paiement ne repond pas. Le paiement est peut-etre en cours : reessayez plus tard.");
        }
        return existing.filter(PaymentInfo::isPaid).orElseThrow(() -> new PaymentException(Reason.UNAVAILABLE,
                "Service de paiement indisponible. Aucun montant n'a ete preleve."));
    }

    private <T> Reply<T> exchange(RestClient.RequestHeadersSpec<?> request, Class<T> type) {
        return request.header(KEY_HEADER, internalKey)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    T body = res.getStatusCode().is2xxSuccessful() ? res.bodyTo(type) : null;
                    return new Reply<>(status, body);
                });
    }

    private void requireKey() {
        if (internalKey == null || internalKey.isBlank()) {
            log.error("booking.internal-key (INTERNAL_API_KEY) is empty: Payment cannot be called");
            throw new PaymentException(Reason.UNAVAILABLE, "Service de paiement indisponible. Aucun montant n'a ete preleve.");
        }
    }

    private static PaymentException unavailable(Exception cause) {
        log.warn("Payment unavailable: {}", cause.getMessage());
        return new PaymentException(Reason.UNAVAILABLE, "Service de paiement indisponible. Aucun montant n'a ete preleve.");
    }

    /** Payment answered outside the agreed contract (401 = wrong internal key, 400 = bad request from Booking...). */
    private static PaymentException contractError(String detail, Long bookingId) {
        log.error("Payment broke its contract for booking {}: {}", bookingId, detail);
        return new PaymentException(Reason.UNAVAILABLE, "Service de paiement indisponible. Aucun montant n'a ete preleve.");
    }

    private record Reply<T>(int status, T body) {}

    /** Body of POST /internal/payments/refund; reason may be null. */
    private record RefundRequest(Long bookingId, String reason) {}
}
