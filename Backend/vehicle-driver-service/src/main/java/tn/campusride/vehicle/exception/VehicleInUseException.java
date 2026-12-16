package tn.campusride.vehicle.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class VehicleInUseException extends RuntimeException {
    public VehicleInUseException(Long vehicleId) {
        super("Suppression refusée : le véhicule " + vehicleId + " est utilisé dans un trajet actif");
    }
}