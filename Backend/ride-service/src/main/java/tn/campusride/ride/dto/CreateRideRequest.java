package tn.campusride.ride.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Corps de POST /api/rides (R-S1). Le conducteur n'y figure PAS : il vient du JWT.
 * Noms de champs alignes sur RideResponse (departureCityId...). preferences est facultatif.
 */
public record CreateRideRequest(
        @NotNull @Positive Long vehicleId,
        @NotNull @Positive Long departureCityId,
        @NotNull @Positive Long destinationCityId,
        @NotBlank @Size(max = 255) String meetingPoint,
        @NotNull @Future LocalDateTime departureTime,
        @NotNull @DecimalMin("0.000") @Digits(integer = 7, fraction = 3) BigDecimal pricePerSeat,
        @NotNull @Min(1) Integer totalSeats,
        @Valid PreferencesRequest preferences
) {
    /** Preferences du trajet (table ride_preferences). Une valeur absente vaut false. */
    public record PreferencesRequest(
            Boolean luggageAllowed,
            Boolean smokingAllowed,
            Boolean petsAllowed,
            Boolean musicAllowed,
            @Size(max = 500) String comment
    ) {}
}
