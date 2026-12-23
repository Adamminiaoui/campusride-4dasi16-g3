package tn.campusride.booking.client.ride;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * What Booking needs from GET /internal/rides/{id}. Ride's JSON field names are not fixed yet
 * (A CONFIRMER in docs/CONTRATS.md); departureTime is read as UTC, like Booking's own dates.
 */
public record RideInfo(Long id, Long driverId, BigDecimal pricePerSeat, int totalSeats, int availableSeats,
                       LocalDateTime departureTime, String status) {}
