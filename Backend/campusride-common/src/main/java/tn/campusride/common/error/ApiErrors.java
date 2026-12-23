package tn.campusride.common.error;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** Format d'erreur commun de l'equipe : { status, error, message, timestamp }. */
public final class ApiErrors {
    private ApiErrors() {}

    /** message : texte fixe ecrit par l'application, jamais une valeur recue du client. */
    public static void write(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":" + status.value() + ",\"error\":\"" + status.getReasonPhrase()
                + "\",\"message\":\"" + message + "\",\"timestamp\":\"" + Instant.now() + "\"}");
    }
}
