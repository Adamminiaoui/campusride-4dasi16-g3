package tn.userservice.client;

public record DriverStatusResponse(Long userId, String verificationStatus, Integer vehicleCount) {
}