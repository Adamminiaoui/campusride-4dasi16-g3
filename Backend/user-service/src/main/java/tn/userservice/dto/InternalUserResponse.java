package tn.userservice.dto;

import java.util.List;

public record InternalUserResponse(
        Long id,
        String firstName,
        String lastName,
        String status,
        List<String> roles,
        Long universityId) {
}