package tn.campusride.vehicle.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<Map<String, Object>> notFound(ResourceNotFoundException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({DuplicatePlateException.class, DataIntegrityViolationException.class})
    ResponseEntity<Map<String, Object>> conflict(RuntimeException ex) {
        String message = ex instanceof DuplicatePlateException || String.valueOf(ex.getMessage()).toLowerCase().contains("plate")
                ? (ex instanceof DuplicatePlateException ? ex.getMessage() : "La plaque est déjà utilisée")
                : "Opération refusée : données liées ou déjà présentes";
        return response(HttpStatus.CONFLICT, message);
    }

    @ExceptionHandler(UserAccountRejectedException.class)
    ResponseEntity<Map<String, Object>> userRejected(UserAccountRejectedException ex) {
        return response(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(VehicleLimitExceededException.class)
    ResponseEntity<Map<String, Object>> vehicleLimit(VehicleLimitExceededException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(UniversityRequiredException.class)
    ResponseEntity<Map<String, Object>> universityRequired(UniversityRequiredException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(UserServiceUnavailableException.class)
    ResponseEntity<Map<String, Object>> userUnavailable(UserServiceUnavailableException ex) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> invalid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .findFirst().orElse("Requête invalide");
        return response(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(VehicleInUseException.class)
    ResponseEntity<Map<String, Object>> inUse(VehicleInUseException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }
    @ExceptionHandler(RideServiceUnavailableException.class)
    ResponseEntity<Map<String, Object>> rideUnavailable(RideServiceUnavailableException ex) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }
    @ExceptionHandler(InvalidVerificationStatusException.class)
    ResponseEntity<Map<String, Object>> badDecision(InvalidVerificationStatusException ex) {
        return response(HttpStatus.BAD_REQUEST, ex.getMessage());
    }
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadable(Exception ex) {
        return response(HttpStatus.BAD_REQUEST, "Corps de requête invalide");
    }
    private ResponseEntity<Map<String, Object>> response(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
