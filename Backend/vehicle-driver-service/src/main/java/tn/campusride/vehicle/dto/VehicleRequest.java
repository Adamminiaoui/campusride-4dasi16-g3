package tn.campusride.vehicle.dto;

import jakarta.validation.constraints.*;

/** driverId et status envoyes par un ancien client sont ignores : ils viennent du jeton et du serveur. */
public record VehicleRequest(@NotBlank @Size(max = 80) String brand, @NotBlank @Size(max = 80) String model,
        @NotBlank @Size(max = 20) String plate, @Min(1) @Max(8) int seats, @NotBlank @Size(max = 40) String color) {
}
