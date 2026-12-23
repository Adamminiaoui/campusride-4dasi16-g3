package tn.campusride.vehicle.controller;

import org.springframework.web.bind.annotation.*;
import tn.campusride.vehicle.dto.VehicleValidity;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.VehicleRepository;

/** Endpoint feuille appele par Ride avant de publier un trajet : ne contacte aucun autre service. */
@RestController
@RequestMapping("/internal/vehicles")
public class InternalVehicleController {
    private final VehicleRepository vehicles;
    public InternalVehicleController(VehicleRepository vehicles) { this.vehicles = vehicles; }

    @GetMapping("/{id}/validity")
    public VehicleValidity validity(@PathVariable("id") Long id, @RequestParam("driverId") Long driverId) {
        var v = vehicles.findById(id).orElseThrow(() -> new ResourceNotFoundException(id));
        boolean valid = v.getDriverId().equals(driverId) && v.getStatus() == VehicleStatus.VERIFIED && !v.isSuspended();
        return new VehicleValidity(valid, v.getSeats(), v.getBrand(), v.getModel(), v.getColor());
    }
}
