package tn.campusride.vehicle.exception;

public class VehicleLimitExceededException extends RuntimeException {
    public VehicleLimitExceededException() {
        super("Un conducteur ne peut pas enregistrer plus de 3 véhicules");
    }
}
