package tn.campusride.ride.client;

/** Echec de l'appel a Vehicle & Driver, deja classe pour que le service metier sache quoi repondre. */
public class VehicleServiceException extends RuntimeException {
    public enum Reason { NOT_FOUND, UNAVAILABLE }

    private final Reason reason;

    public VehicleServiceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() { return reason; }
}
