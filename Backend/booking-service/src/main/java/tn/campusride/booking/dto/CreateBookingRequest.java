package tn.campusride.booking.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * Body of POST /api/bookings (B-B1). No passenger id and no price: the passenger comes from the JWT,
 * the price from Ride. The card number is only passed to Payment, never stored or logged by Booking.
 */
public record CreateBookingRequest(
        @NotNull @Positive Long rideId,
        @NotNull @Min(1) @Max(8) Integer seats,
        @NotBlank @Pattern(regexp = "\\d{12,19}", message = "doit contenir 12 a 19 chiffres") String cardNumber) {

    @Override
    public String toString() {
        return "CreateBookingRequest[rideId=" + rideId + ", seats=" + seats + ", card=****]";
    }
}
