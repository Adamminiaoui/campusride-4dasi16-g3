package tn.campusride.vehicle.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class RideServiceUnavailableException extends RuntimeException {
    public RideServiceUnavailableException(String message) {
        super(message);
    }

    public RideServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}