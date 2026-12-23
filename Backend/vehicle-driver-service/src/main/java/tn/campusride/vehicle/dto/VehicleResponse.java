package tn.campusride.vehicle.dto;

import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VehicleStatus;

public record VehicleResponse(Long id, Long driverId, String brand, String model, String plate, int seats, String color,
        VehicleStatus status, boolean suspended, int completedRides, boolean maintenanceDue) {
    public static VehicleResponse from(Vehicle v) {
        return new VehicleResponse(v.getId(), v.getDriverId(), v.getBrand(), v.getModel(), v.getPlate(), v.getSeats(),
                v.getColor(), v.getStatus(), v.isSuspended(), v.getCompletedRides(), v.isMaintenanceDue());
    }
}
