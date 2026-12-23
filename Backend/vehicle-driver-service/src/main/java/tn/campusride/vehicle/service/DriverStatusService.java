package tn.campusride.vehicle.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tn.campusride.vehicle.dto.DriverStatusResponse;
import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.repository.VehicleRepository;

import java.util.List;

@Service
public class DriverStatusService {
    private final VehicleRepository vehicles;

    public DriverStatusService(VehicleRepository vehicles) {
        this.vehicles = vehicles;
    }

    @Transactional(readOnly = true)
    public DriverStatusResponse getStatus(Long userId) {
        List<Vehicle> driverVehicles = vehicles.findByDriverId(userId);
        return new DriverStatusResponse(userId, computeStatus(driverVehicles), driverVehicles.size());
    }

    private String computeStatus(List<Vehicle> list) {
        if (has(list, VehicleStatus.VERIFIED)) return "VERIFIED";
        if (has(list, VehicleStatus.PENDING)) return "PENDING";
        if (has(list, VehicleStatus.REJECTED)) return "REJECTED";
        return "NONE";
    }

    private boolean has(List<Vehicle> list, VehicleStatus status) {
        return list.stream().anyMatch(v -> !v.isSuspended() && v.getStatus() == status);
    }
}