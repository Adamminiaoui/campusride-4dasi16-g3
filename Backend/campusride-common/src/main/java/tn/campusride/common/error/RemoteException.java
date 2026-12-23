package tn.campusride.common.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

/** Echec d'un appel a un autre microservice : 503 s'il est injoignable, sinon son propre code d'erreur metier. */
public class RemoteException extends ResponseStatusException {
    private final String service;

    public RemoteException(String service, HttpStatusCode status, String message, Throwable cause) {
        super(status, message, cause);
        this.service = service;
    }

    public static RemoteException unavailable(String service, Throwable cause) {
        return new RemoteException(service, HttpStatus.SERVICE_UNAVAILABLE, service + " est indisponible", cause);
    }

    public String service() { return service; }
    public boolean isUnavailable() { return getStatusCode().value() == HttpStatus.SERVICE_UNAVAILABLE.value(); }
    public boolean is(HttpStatus status) { return getStatusCode().value() == status.value(); }
}
