package tn.userservice.dto;

import java.util.List;

public record DriverRoleResponse(Long userId, List<String> roles) {
}