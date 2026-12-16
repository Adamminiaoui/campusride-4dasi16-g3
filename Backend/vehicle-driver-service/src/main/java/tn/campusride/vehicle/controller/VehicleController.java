
package tn.campusride.vehicle.controller;

import org.springframework.beans.factory.annotation.Value;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.exception.DuplicatePlateException;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.VehicleRepository;
import tn.campusride.vehicle.service.VehicleDeletionService;
import tn.campusride.vehicle.service.VehicleRegistrationService;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {

    private final VehicleRepository vehicles;
    private final VehicleRegistrationService registrationService;
    private final VehicleDeletionService deletionService;

    @Value("${server.port}")
    private String port;

    public VehicleController(
            VehicleRepository vehicles,
            VehicleRegistrationService registrationService,
            VehicleDeletionService deletionService) {

        this.vehicles = vehicles;
        this.registrationService = registrationService;
        this.deletionService = deletionService;
    }

    @GetMapping("/hello")
    public String hello() {
        return "Vehicle & Driver Service OK - port " + port;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Vehicle create(@Valid @RequestBody Vehicle vehicle) {
        return registrationService.register(vehicle);
    }

    @GetMapping
    public List<Vehicle> getAll() {
        return vehicles.findAll();
    }

    @GetMapping("/{id}")
    public Vehicle getOne(@PathVariable("id") Long id) {
        return findVehicle(id);
    }

    @PutMapping("/{id}")
    public Vehicle update(
            @PathVariable("id") Long id,
            @Valid @RequestBody Vehicle input) {

        Vehicle vehicle = findVehicle(id);

        ensurePlateAvailable(input.getPlate(), id);

        vehicle.setDriverId(input.getDriverId());
        vehicle.setBrand(input.getBrand());
        vehicle.setModel(input.getModel());
        vehicle.setPlate(input.getPlate());
        vehicle.setSeats(input.getSeats());
        vehicle.setColor(input.getColor());
        vehicle.setStatus(input.getStatus());

        return vehicles.save(vehicle);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        deletionService.delete(id);
    }

    private Vehicle findVehicle(Long id) {
        return vehicles.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
    }

    private void ensurePlateAvailable(String plate, Long currentId) {

        boolean exists = currentId == null
                ? vehicles.existsByPlateIgnoreCase(plate)
                : vehicles.existsByPlateIgnoreCaseAndIdNot(plate, currentId);

        if (exists) {
            throw new DuplicatePlateException(plate);
        }
    }
}
