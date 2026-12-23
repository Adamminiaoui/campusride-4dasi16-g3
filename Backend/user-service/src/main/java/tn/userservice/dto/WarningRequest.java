package tn.userservice.dto;

import jakarta.validation.constraints.*;

public record WarningRequest(@NotNull @Positive Long reportId, @NotBlank @Size(max = 500) String reason) {
}
