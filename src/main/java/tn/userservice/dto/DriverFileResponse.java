package tn.userservice.dto;

import java.util.List;

public record DriverFileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String status,
        List<String> roles,
        Long universityId,
        String verificationStatus,
        Integer vehicleCount,
        List<String> unavailableSections) {
}