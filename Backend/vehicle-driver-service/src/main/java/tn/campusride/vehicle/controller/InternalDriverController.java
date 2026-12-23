package tn.campusride.vehicle.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tn.campusride.vehicle.dto.DriverStatusResponse;
import tn.campusride.vehicle.service.DriverStatusService;

@RestController
@RequestMapping("/internal/drivers")
@Tag(name = "internal-driver-controller", description = "Endpoints internes appelés par le User Service")
public class InternalDriverController {
    private final DriverStatusService driverStatusService;

    public InternalDriverController(DriverStatusService driverStatusService) {
        this.driverStatusService = driverStatusService;
    }

    @GetMapping("/{userId}/status")
    @Operation(summary = "Statut du dossier conducteur",
            description = "VERIFIED si un véhicule est vérifié, sinon PENDING, sinon REJECTED, sinon NONE.")
    public DriverStatusResponse status(@PathVariable("userId") Long userId) {
        return driverStatusService.getStatus(userId);
    }
}