package tn.campusride.vehicle.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfile(
        Long id,
        String firstName,
        String lastName,
        String status,
        List<String> roles,
        Long universityId) {
}
