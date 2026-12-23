package tn.campusride.ride.service;

import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.ride.client.VehicleClient;
import tn.campusride.ride.client.VehicleServiceException;
import tn.campusride.ride.client.VehicleValidity;
import tn.campusride.ride.dto.CreateRideRequest;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.events.RideEvents;
import tn.campusride.ride.entity.City;
import tn.campusride.ride.entity.Ride;
import tn.campusride.ride.entity.RidePreference;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.CityRepository;
import tn.campusride.ride.repository.RideRepository;
import tn.campusride.ride.security.AuthenticatedUser;

/**
 * R-S1 - Publier un trajet (POST /api/rides), synchrone avec UN service : Vehicle & Driver.
 *
 * Ordre des controles : d'abord tout ce que Ride peut verifier seul (rapide, sans reseau), puis l'appel a
 * Vehicle & Driver, puis l'enregistrement. On n'appelle donc pas un autre service pour une demande deja fausse,
 * et on ne garde jamais une transaction ouverte pendant un appel reseau.
 */
@Profile("crud")
@Service
public class RidePublicationService {
    private final RideRepository rides;
    private final CityRepository cities;
    private final VehicleClient vehicles;
    private final TransactionTemplate transaction;
    private final Duration minGap;
    private final RideEvents events;

    public RidePublicationService(RideRepository rides, CityRepository cities, VehicleClient vehicles,
                                  TransactionTemplate transaction, RideEvents events,
                                  @Value("${campusride.ride.min-gap-between-rides:3h}") Duration minGap) {
        this.rides = rides;
        this.cities = cities;
        this.vehicles = vehicles;
        this.transaction = transaction;
        this.minGap = minGap;
        this.events = events;
    }

    public RideResponse publish(AuthenticatedUser driver, CreateRideRequest request) {
        // Regle 1 : seul un conducteur peut publier (le role DRIVER est donne quand un vehicule est valide).
        if (!driver.hasRole("DRIVER")) {
            throw error(HttpStatus.FORBIDDEN, "Seul un utilisateur ayant le role DRIVER peut publier un trajet.");
        }
        // Regle 2 : deux villes connues et differentes.
        if (request.departureCityId().equals(request.destinationCityId())) {
            throw error(HttpStatus.BAD_REQUEST, "La ville de depart et la ville de destination doivent etre differentes.");
        }
        City departure = city(request.departureCityId());
        City destination = city(request.destinationCityId());
        // Regle 3 (departure dans le futur) : deja garantie par @Future sur la requete.
        // Regle 4 : pas de chevauchement avec un autre trajet du conducteur. Controle local, avant l'appel reseau.
        checkNoOverlap(driver.id(), request.departureTime());

        // Regle 5 : le vehicule est VERIFIED et appartient au conducteur (seul appel a un autre service).
        VehicleValidity vehicle = checkVehicle(request.vehicleId(), driver.id());
        // Regle 6 : pas plus de places proposees que le vehicule n'en a.
        if (request.totalSeats() > vehicle.seats()) {
            throw error(HttpStatus.BAD_REQUEST, "Le vehicule a " + vehicle.seats() + " place(s) : impossible d'en proposer "
                    + request.totalSeats() + ".");
        }

        // Enregistrement : trajet + preferences dans la meme transaction (rapport v4).
        return transaction.execute(status -> {
            // On re-verifie le chevauchement : le conducteur a pu publier un autre trajet pendant l'appel a Vehicle.
            checkNoOverlap(driver.id(), request.departureTime());
            Ride ride = new Ride();
            ride.setDriverId(driver.id());
            ride.setVehicleId(request.vehicleId());
            ride.setDepartureCity(departure);
            ride.setDestinationCity(destination);
            ride.setMeetingPoint(request.meetingPoint().trim());
            ride.setDepartureTime(request.departureTime());
            ride.setPricePerSeat(request.pricePerSeat());
            ride.setTotalSeats(request.totalSeats());
            ride.setAvailableSeats(request.totalSeats());   // au depart, toutes les places sont libres
            ride.setStatus(RideStatus.PUBLISHED);
            ride.setPreference(preferences(request.preferences()));
            RideResponse published = RideResponse.from(rides.save(ride));
            events.published(published);   // R-A1
            return published;
        });
    }

    private City city(Long id) {
        return cities.findById(id).orElseThrow(() -> error(HttpStatus.BAD_REQUEST,
                "Ville inconnue : " + id + ". Choisissez une ville de la liste GET /api/cities."));
    }

    private void checkNoOverlap(Long driverId, LocalDateTime departure) {
        rides.findFirstByDriverIdAndStatusInAndDepartureTimeBetweenOrderByDepartureTimeAsc(
                        driverId, RideQueryService.ACTIVE_STATUSES, departure.minus(minGap), departure.plus(minGap))
                .ifPresent(other -> {
                    throw error(HttpStatus.CONFLICT, "RIDE_OVERLAP : vous avez deja le trajet " + other.getId()
                            + " au depart de " + other.getDepartureTime() + ". Deux trajets doivent etre espaces d'au moins "
                            + minGap.toHours() + " h.");
                });
    }

    private VehicleValidity checkVehicle(Long vehicleId, Long driverId) {
        VehicleValidity vehicle;
        try {
            vehicle = vehicles.checkValidity(vehicleId, driverId);
        } catch (VehicleServiceException ex) {
            if (ex.getReason() == VehicleServiceException.Reason.NOT_FOUND) {
                throw error(HttpStatus.FORBIDDEN, "Vehicule introuvable : " + vehicleId + ".");
            }
            throw error(HttpStatus.SERVICE_UNAVAILABLE,
                    "Vehicle & Driver est indisponible : impossible de verifier le vehicule. Reessayez plus tard.");
        }
        if (!vehicle.valid()) {
            throw error(HttpStatus.FORBIDDEN, "Le vehicule " + vehicleId
                    + " n'est pas verifie ou ne vous appartient pas.");
        }
        return vehicle;
    }

    private static RidePreference preferences(CreateRideRequest.PreferencesRequest input) {
        RidePreference preference = new RidePreference();
        if (input != null) {
            preference.setLuggageAllowed(Boolean.TRUE.equals(input.luggageAllowed()));
            preference.setSmokingAllowed(Boolean.TRUE.equals(input.smokingAllowed()));
            preference.setPetsAllowed(Boolean.TRUE.equals(input.petsAllowed()));
            preference.setMusicAllowed(Boolean.TRUE.equals(input.musicAllowed()));
            preference.setComment(input.comment() == null || input.comment().isBlank() ? null : input.comment().trim());
        }
        return preference;
    }

    private static CrudException error(HttpStatus status, String message) {
        return new CrudException(status, message);
    }
}
