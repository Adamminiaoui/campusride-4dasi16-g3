package tn.userservice.dto;

import java.util.List;

public record UserSummaryResponse(Long id, String firstName, String lastName, String email, String status, List<String> roles, String university) {
}
