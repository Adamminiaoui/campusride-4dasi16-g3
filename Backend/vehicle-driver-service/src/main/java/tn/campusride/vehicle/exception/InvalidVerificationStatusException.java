package tn.campusride.vehicle.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidVerificationStatusException extends RuntimeException {
    public InvalidVerificationStatusException(String status) {
        super("Statut invalide : « " + status + " ». Valeurs acceptées : VERIFIED, REJECTED");
    }
}