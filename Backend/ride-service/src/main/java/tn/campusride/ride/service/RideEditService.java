package tn.campusride.ride.service;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tn.campusride.common.http.ServiceCaller;
import tn.campusride.ride.client.VehicleClient;
import tn.campusride.ride.client.VehicleServiceException;
import tn.campusride.ride.dto.CreateRideRequest;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.entity.Ride;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.CityRepository;
import tn.campusride.ride.repository.RideRepository;

/**
 * R-B2 : Booking dit s'il y a des passagers, Vehicle & Driver valide le vehicule.
 * Avec des passagers, trajet, heure, prix et vehicule sont figes ; seuls le lieu de rendez-vous et les places changent.
 */
@Profile("crud")
@Service
public class RideEditService {
    public record BookingCount(Long rideId, int count, int seats) {}
    private final RideRepository rides;
    private final CityRepository cities;
    private final VehicleClient vehicles;
    private final ServiceCaller booking;
    private final TransactionTemplate tx;

    public RideEditService(RideRepository rides, CityRepository cities, VehicleClient vehicles, TransactionTemplate tx,
                           @LoadBalanced RestClient.Builder http) {
        this.rides = rides;
        this.cities = cities;
        this.vehicles = vehicles;
        this.tx = tx;
        this.booking = new ServiceCaller(http, "booking-service");
    }

    public RideResponse edit(Long id, Long driverId, CreateRideRequest request) {
        Ride current = rides.findWithCitiesById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Trajet introuvable : " + id));
        checkEditable(current, driverId);
        if (request.departureCityId().equals(request.destinationCityId())) {
            throw error(HttpStatus.BAD_REQUEST, "La ville de depart et la ville de destination doivent etre differentes.");
        }
        BookingCount booked = booking.get(BookingCount.class, "/internal/bookings/ride/{id}/count", id);
        if (booked.count() > 0 && changesTrip(current, request)) throw frozen();
        checkVehicle(request, driverId);

        return tx.execute(status -> {
            Ride ride = rides.findForUpdate(id).orElseThrow();
            checkEditable(ride, driverId);
            // Les places prises sont relues sous verrou : une reservation a pu arriver pendant les appels.
            int taken = ride.getTotalSeats() - ride.getAvailableSeats();
            if (taken > 0 && changesTrip(ride, request)) throw frozen();
            if (request.totalSeats() < taken) {
                throw error(HttpStatus.CONFLICT, "Impossible : " + taken + " place(s) deja reservee(s).");
            }
            ride.setDepartureCity(cities.findById(request.departureCityId()).orElseThrow(() -> unknownCity()));
            ride.setDestinationCity(cities.findById(request.destinationCityId()).orElseThrow(() -> unknownCity()));
            ride.setVehicleId(request.vehicleId());
            ride.setMeetingPoint(request.meetingPoint().trim());
            ride.setDepartureTime(request.departureTime());
            ride.setPricePerSeat(request.pricePerSeat());
            ride.setTotalSeats(request.totalSeats());
            ride.setAvailableSeats(request.totalSeats() - taken);
            ride.setStatus(ride.getAvailableSeats() == 0 ? RideStatus.FULL : RideStatus.PUBLISHED);
            return RideResponse.from(ride);
        });
    }

    private void checkVehicle(CreateRideRequest request, Long driverId) {
        try {
            var vehicle = vehicles.checkValidity(request.vehicleId(), driverId);
            if (!vehicle.valid()) throw error(HttpStatus.FORBIDDEN, "Ce vehicule n'est pas verifie ou ne vous appartient pas.");
            if (request.totalSeats() > vehicle.seats()) {
                throw error(HttpStatus.BAD_REQUEST, "Le vehicule a " + vehicle.seats() + " place(s).");
            }
        } catch (VehicleServiceException ex) {
            throw ex.getReason() == VehicleServiceException.Reason.NOT_FOUND
                    ? error(HttpStatus.FORBIDDEN, "Vehicule introuvable.")
                    : error(HttpStatus.SERVICE_UNAVAILABLE, "Vehicle & Driver est indisponible. Reessayez plus tard.");
        }
    }

    private static void checkEditable(Ride ride, Long driverId) {
        if (!ride.getDriverId().equals(driverId)) throw error(HttpStatus.FORBIDDEN, "Ce trajet n'est pas le votre.");
        if (!RideQueryService.ACTIVE_STATUSES.contains(ride.getStatus())) {
            throw error(HttpStatus.CONFLICT, "RIDE_CLOSED : le trajet est " + ride.getStatus() + ".");
        }
    }

    private static boolean changesTrip(Ride ride, CreateRideRequest r) {
        return !ride.getDepartureCity().getId().equals(r.departureCityId())
                || !ride.getDestinationCity().getId().equals(r.destinationCityId())
                || !ride.getDepartureTime().equals(r.departureTime()) || !ride.getVehicleId().equals(r.vehicleId())
                || ride.getPricePerSeat().compareTo(r.pricePerSeat()) != 0;
    }

    private static CrudException frozen() {
        return error(HttpStatus.CONFLICT, "Des passagers ont reserve : villes, heure, prix et vehicule ne peuvent plus changer.");
    }

    private static CrudException unknownCity() { return error(HttpStatus.BAD_REQUEST, "Ville inconnue."); }
    private static CrudException error(HttpStatus status, String message) { return new CrudException(status, message); }
}
