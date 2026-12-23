package tn.campusride.payment.exception;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Gestionnaire global d'exceptions REST.
 *
 * Toutes les réponses d'erreur respectent le format uniforme :
 * <pre>
 * {
 *   "status": 404,
 *   "error": "Not Found",
 *   "message": "...",
 *   "timestamp": "2026-11-26T21:00:00"
 * }
 * </pre>
 *
 * Les messages sont en français, sans détail technique (pas de trace, pas de SQL,
 * pas de nom de classe interne). Les détails sont réservés aux logs serveur.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // -------------------------------------------------------------------------
    // 404 — Ressource introuvable (Refund, Payment, Transaction, User, Booking)
    // -------------------------------------------------------------------------
    @ExceptionHandler({
            RefundNotFoundException.class,
            PaymentNotFoundException.class,
            TransactionNotFoundException.class,
            UserNotFoundException.class,
            BookingNotFoundException.class
    })
    public ResponseEntity<Map<String, Object>> handleNotFound(RuntimeException ex) {
        log.warn("Ressource introuvable : {}", ex.getMessage());
        return build(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 403 — Utilisateur désactivé
    // -------------------------------------------------------------------------
    @ExceptionHandler(UserDisabledException.class)
    public ResponseEntity<Map<String, Object>> handleUserDisabled(UserDisabledException ex) {
        log.warn("Accès refusé (utilisateur désactivé) : {}", ex.getMessage());
        return build(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 402 — Paiement refusé
    // -------------------------------------------------------------------------
    @ExceptionHandler(PaymentDeclinedException.class)
    public ResponseEntity<Map<String, Object>> handlePaymentDeclined(PaymentDeclinedException ex) {
        log.warn("Paiement refusé : {}", ex.getMessage());
        return build(HttpStatus.PAYMENT_REQUIRED, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 400 — Validation, contraintes métier booking
    // -------------------------------------------------------------------------
    @ExceptionHandler({
            BookingNotConfirmedException.class,
            BookingCancelledException.class,
            BookingAlreadyPaidException.class,
            BookingAmountMismatchException.class,
            BookingNotRefundableException.class
    })
    public ResponseEntity<Map<String, Object>> handleBookingBusinessRules(RuntimeException ex) {
        log.warn("Violation d'une règle métier booking : {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 409 — Doublon (Refund ou Payment)
    // -------------------------------------------------------------------------
    @ExceptionHandler({
            DuplicateRefundException.class,
            DuplicatePaymentException.class
    })
    public ResponseEntity<Map<String, Object>> handleDuplicate(RuntimeException ex) {
        log.warn("Tentative de doublon : {}", ex.getMessage());
        return build(HttpStatus.CONFLICT, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 409 — Violation de contrainte de base (race condition, contrainte UNIQUE)
    // Le détail SQL n'est JAMAIS exposé au client.
    // -------------------------------------------------------------------------
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.error("Violation de contrainte base de données : {}", ex.getMessage());
        return build(HttpStatus.CONFLICT,
                "Un remboursement existe déjà pour ce paiement (contrainte d'unicité).");
    }

    // -------------------------------------------------------------------------
    // 400 — Validation Bean Validation (@Valid sur le body)
    // Liste les champs invalides sans reprendre leur valeur.
    // -------------------------------------------------------------------------
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + " : " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Données invalides dans le corps de la requête : {}", detail);
        return build(HttpStatus.BAD_REQUEST, "Données invalides — " + detail);
    }

    // -------------------------------------------------------------------------
    // 400 — JSON mal formé (corps absent ou syntaxe incorrecte)
    // -------------------------------------------------------------------------
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Corps de requête illisible : {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "Le corps de la requête est absent ou mal formé.");
    }

    // -------------------------------------------------------------------------
    // 400 — Identifiant d'URL non numérique (ex. GET /api/refunds/abc)
    // -------------------------------------------------------------------------
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("Type de paramètre invalide — paramètre '{}' : {}", ex.getName(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                "Le paramètre '" + ex.getName() + "' doit être un entier numérique valide.");
    }

    // -------------------------------------------------------------------------
    // 400 — Paramètre de requête manquant (ex. ?userId=... absent)
    // -------------------------------------------------------------------------
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(MissingServletRequestParameterException ex) {
        log.warn("Paramètre requis manquant : {}", ex.getParameterName());
        return build(HttpStatus.BAD_REQUEST,
                "Le paramètre requis '" + ex.getParameterName() + "' est absent.");
    }

    // -------------------------------------------------------------------------
    // 400 — Argument invalide
    // -------------------------------------------------------------------------
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Argument invalide : {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 400 — Violation de contrainte sur paramètre de chemin (@Validated au niveau classe)
    // -------------------------------------------------------------------------
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {
        log.warn("Violation de contrainte : {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "Paramètre invalide : " + ex.getMessage());
    }

    // -------------------------------------------------------------------------
    // 404 — Ressource statique introuvable (ex. /payment-ui/inexistant.html)
    // Spring 6.1+ : NoResourceFoundException remplace l'ancien comportement.
    // -------------------------------------------------------------------------
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFound(NoResourceFoundException ex) {
        log.warn("Ressource statique introuvable : {}", ex.getResourcePath());
        return build(HttpStatus.NOT_FOUND, "Ressource introuvable : " + ex.getResourcePath());
    }

    // -------------------------------------------------------------------------
    // 500 — Erreur interne générique (message neutre au client, détail dans les logs)
    // -------------------------------------------------------------------------
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        log.error("Erreur interne non gérée", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "Une erreur interne s'est produite. Veuillez contacter l'équipe technique.");
    }

    // -------------------------------------------------------------------------
    // Méthode utilitaire : construit le corps de réponse standard
    // -------------------------------------------------------------------------
    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status",    status.value());
        body.put("error",     status.getReasonPhrase());
        body.put("message",   message);
        // Timestamp en String ISO 8601 pour éviter tout problème de sérialisation Jackson 3.
        body.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        return ResponseEntity.status(status).body(body);
    }
}
