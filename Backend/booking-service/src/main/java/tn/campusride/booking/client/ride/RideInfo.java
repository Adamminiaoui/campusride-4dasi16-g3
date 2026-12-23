package tn.campusride.booking.client.ride;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * What Booking needs from GET /internal/rides/{id}. departureTime is local time
 * (Africa/Tunis), like in Ride.
 */
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public record RideInfo(Long id, Long driverId, BigDecimal pricePerSeat, int totalSeats, int availableSeats,
                       LocalDateTime departureTime, String status) {}
