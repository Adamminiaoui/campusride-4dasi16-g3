package tn.campusride.booking.exception;

import java.time.Instant;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tn.campusride.booking.client.payment.PaymentException;
import tn.campusride.booking.client.ride.RideException;

@Profile("crud")
@RestControllerAdvice(basePackages = "tn.campusride.booking.controller")
public class CrudExceptionHandler {
    public record ApiError(int status, String error, String message, Instant timestamp) {}

    @ExceptionHandler(CrudException.class)
    ResponseEntity<ApiError> handleCrud(CrudException exception) {
        return error(exception.getStatus(), exception.getMessage());
    }

    @ExceptionHandler(PaymentException.class)
    ResponseEntity<ApiError> handlePayment(PaymentException exception) {
        return error(exception.getStatus(), exception.getMessage());
    }

    @ExceptionHandler(RideException.class)
    ResponseEntity<ApiError> handleRide(RideException exception) {
        return error(exception.getStatus(), exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
            .map(e -> e.getField() + " : " + e.getDefaultMessage()).sorted().collect(Collectors.joining(" ; "));
        return error(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> handleInvalidInput(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "Requete invalide. Verifiez les nombres, les dates et le statut (PENDING, CONFIRMED, CANCELLED, COMPLETED).");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException exception) {
        return error(HttpStatus.BAD_REQUEST, "Parametre obligatoire manquant : " + exception.getParameterName());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiError> handleParameterValidation(HandlerMethodValidationException exception) {
        String message = exception.getParameterValidationResults().stream()
            .flatMap(r -> r.getResolvableErrors().stream()
                .map(e -> parameterName(r.getMethodParameter()) + " : " + e.getDefaultMessage()))
            .sorted().collect(Collectors.joining(" ; "));
        return error(HttpStatus.BAD_REQUEST, message);
    }

    /** Uses the @RequestParam/@PathVariable name: Java parameter names are not kept in the bytecode. */
    private static String parameterName(org.springframework.core.MethodParameter parameter) {
        RequestParam requestParam = parameter.getParameterAnnotation(RequestParam.class);
        if (requestParam != null && !requestParam.value().isBlank()) return requestParam.value();
        PathVariable pathVariable = parameter.getParameterAnnotation(PathVariable.class);
        if (pathVariable != null && !pathVariable.value().isBlank()) return pathVariable.value();
        return parameter.getParameterName() != null ? parameter.getParameterName() : "parametre";
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleConflict(DataIntegrityViolationException exception) {
        return error(HttpStatus.CONFLICT, "Cette operation entre en conflit avec les donnees enregistrees.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiError> handleDatabaseError(DataAccessException exception) {
        org.slf4j.LoggerFactory.getLogger(CrudExceptionHandler.class).error("Erreur de base du CRUD Booking", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur d'acces a la base de donnees. Consultez les journaux du service.");
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), status.getReasonPhrase(), message, Instant.now()));
    }
}
