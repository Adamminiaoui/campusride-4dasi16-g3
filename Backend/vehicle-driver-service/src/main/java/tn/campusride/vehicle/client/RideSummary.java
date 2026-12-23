package tn.campusride.vehicle.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RideSummary(Long id, Long vehicleId, String status) {
}