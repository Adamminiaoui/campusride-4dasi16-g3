package tn.campusride.vehicle.dto;

import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.entity.VerificationRequest;

import java.time.LocalDateTime;

public record VerificationDecisionResponse(
        Long id,
        Long vehicleId,
        Long driverId,
        VehicleStatus status,
        String adminComment,
        LocalDateTime decidedAt) {

    public static VerificationDecisionResponse from(VerificationRequest request) {
        return new VerificationDecisionResponse(
                request.getId(),
                request.getVehicle().getId(),
                request.getVehicle().getDriverId(),
                request.getStatus(),
                request.getAdminComment(),
                request.getDecidedAt());
    }
}