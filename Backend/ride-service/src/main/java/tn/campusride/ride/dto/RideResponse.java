package tn.campusride.ride.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import tn.campusride.ride.entity.Ride;
import tn.campusride.ride.entity.RideStatus;

/**
 * Vue d'un trajet renvoyee aux autres services.
 * Noms de champs repris du rapport v4 (departureCity, pricePerSeat...). A CONFIRMER AVEC L'EQUIPE :
 * recommendation-service attend fromCityId / toCityId / price. Tout renommage se fait ici, et seulement ici.
 */
public record RideResponse(
        Long id,
        Long driverId,
        Long vehicleId,
        Long departureCityId,
        String departureCity,
        Long destinationCityId,
        String destinationCity,
        String meetingPoint,
        LocalDateTime departureTime,
        BigDecimal pricePerSeat,
        int totalSeats,
        int availableSeats,
        RideStatus status
) {
    public static RideResponse from(Ride ride) {
        return new RideResponse(
                ride.getId(), ride.getDriverId(), ride.getVehicleId(),
                ride.getDepartureCity().getId(), ride.getDepartureCity().getName(),
                ride.getDestinationCity().getId(), ride.getDestinationCity().getName(),
                ride.getMeetingPoint(), ride.getDepartureTime(), ride.getPricePerSeat(),
                ride.getTotalSeats(), ride.getAvailableSeats(), ride.getStatus());
    }
}
