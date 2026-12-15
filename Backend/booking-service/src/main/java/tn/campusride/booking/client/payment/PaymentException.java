package tn.campusride.booking.client.payment;

import org.springframework.http.HttpStatus;

/** A Payment call that did not succeed, with the HTTP status Booking returns to its own caller. */
public class PaymentException extends RuntimeException {

    public enum Reason {
        /** 402: card refused (test card ending in 0002). */
        DECLINED(HttpStatus.PAYMENT_REQUIRED),
        /** 403: Payment found the payer's account disabled. */
        USER_DISABLED(HttpStatus.FORBIDDEN),
        /** 404: Payment does not know the payer. */
        USER_NOT_FOUND(HttpStatus.NOT_FOUND),
        /** 404 on a refund: no payment exists for this booking (it was never paid). */
        NO_PAYMENT(HttpStatus.NOT_FOUND),
        /** Payment unreachable, too slow, or answering outside its contract: nothing was charged. */
        UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
        /** The charge may or may not have gone through (timeout, and the follow-up check failed too). */
        UNCERTAIN(HttpStatus.SERVICE_UNAVAILABLE);

        private final HttpStatus status;
        Reason(HttpStatus status) { this.status = status; }
        public HttpStatus status() { return status; }
    }

    private final Reason reason;

    public PaymentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() { return reason; }
    public HttpStatus getStatus() { return reason.status(); }
}
