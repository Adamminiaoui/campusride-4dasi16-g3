package tn.campusride.booking.client.ride;

import org.springframework.http.HttpStatus;

/** A Ride call that did not succeed, with the HTTP status Booking returns to its own caller. */
public class RideException extends RuntimeException {

    public enum Reason {
        NOT_FOUND(HttpStatus.NOT_FOUND),
        /** 409 RIDE_FULL: not enough seats left (atomic on Ride's side). */
        FULL(HttpStatus.CONFLICT),
        /** 409 : trajet clos, deja parti ou pas encore parti. */
        CONFLICT(HttpStatus.CONFLICT),
        UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);

        private final HttpStatus status;
        Reason(HttpStatus status) { this.status = status; }
        public HttpStatus status() { return status; }
    }

    private final Reason reason;

    public RideException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() { return reason; }
    public HttpStatus getStatus() { return reason.status(); }
}
