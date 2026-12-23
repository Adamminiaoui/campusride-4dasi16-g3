package tn.userservice.dto;

public record WarningResponse(Long userId, int warningCount, String status) {
}
