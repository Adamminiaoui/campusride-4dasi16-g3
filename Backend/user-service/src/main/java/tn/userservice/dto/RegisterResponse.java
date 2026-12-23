package tn.userservice.dto;

import java.util.List;

public record RegisterResponse(Long id, String firstName, String lastName,
                               String email, List<String> roles) {
}