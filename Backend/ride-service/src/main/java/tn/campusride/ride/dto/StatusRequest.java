package tn.campusride.ride.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tn.campusride.ride.entity.RideStatus;

/**
 * Corps de PUT /internal/rides/{id}/status : Booking transmet la cible (CANCELLED ou COMPLETED)
 * et l'identifiant du conducteur qui a lance l'operation, que Ride controle. Format A CONFIRMER AVEC LE MEMBRE 4.
 */
public record StatusRequest(
        @NotNull RideStatus status,
        @NotNull @Positive Long driverId
) {}
