package tn.campusride.ride.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Corps de PUT /internal/rides/{id}/seats : delta negatif = reserver, positif = liberer (rapport v4 : -n / +n).
 * Zero est refuse (400). Format A CONFIRMER AVEC LE MEMBRE 4 (Booking).
 */
public record SeatsRequest(@NotNull Integer delta) {}
