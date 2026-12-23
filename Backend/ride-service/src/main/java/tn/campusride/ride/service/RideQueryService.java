package tn.campusride.ride.service;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.RideRepository;

/** Lectures de trajets. Ne lit que ride_db et n'appelle aucun service : endpoints "feuilles" (regle D4). */
@Profile("crud")
@Service
@Transactional(readOnly = true)
public class RideQueryService {
    /** Au-dela, l'appelant doit decouper sa demande : protege la base contre une requete demesuree. */
    public static final int MAX_IDS = 100;

    /**
     * Un trajet est "actif" tant qu'il n'est pas cloture (PUBLISHED ou FULL), meme si l'heure de depart est passee :
     * le conducteur doit encore le terminer, donc on ne peut ni supprimer son compte ni son vehicule.
     */
    public static final Set<RideStatus> ACTIVE_STATUSES = EnumSet.of(RideStatus.PUBLISHED, RideStatus.FULL);

    private final RideRepository rides;

    public RideQueryService(RideRepository rides) { this.rides = rides; }

    public RideResponse getRide(Long id) {
        return rides.findWithCitiesById(id)
                .map(RideResponse::from)
                .orElseThrow(() -> new CrudException(HttpStatus.NOT_FOUND, "Trajet introuvable : " + id));
    }

    /** Trajets demandes qui existent, tries par id. Les ids inconnus sont simplement absents de la reponse. */
    public List<RideResponse> getRides(List<Long> ids) {
        Set<Long> distinct = new LinkedHashSet<>(ids);
        if (distinct.isEmpty()) throw badRequest("Le parametre ids est vide.");
        if (distinct.size() > MAX_IDS) throw badRequest("Trop d'identifiants : " + MAX_IDS + " maximum par appel.");
        if (distinct.stream().anyMatch(id -> id == null || id <= 0)) {
            throw badRequest("Les identifiants doivent etre des entiers positifs.");
        }
        return rides.findWithCitiesByIdInOrderByIdAsc(distinct).stream().map(RideResponse::from).toList();
    }

    /** Exactement un critere : driverId (suppression de compte) ou vehicleId (suppression de vehicule). */
    public List<RideResponse> getActiveRides(Long driverId, Long vehicleId) {
        if ((driverId == null) == (vehicleId == null)) {
            throw badRequest("Indiquez soit driverId, soit vehicleId (un seul des deux).");
        }
        Long value = driverId != null ? driverId : vehicleId;
        if (value <= 0) throw badRequest("L'identifiant doit etre un entier positif.");
        var found = driverId != null
                ? rides.findByDriverIdAndStatusInOrderByDepartureTimeAsc(driverId, ACTIVE_STATUSES)
                : rides.findByVehicleIdAndStatusInOrderByDepartureTimeAsc(vehicleId, ACTIVE_STATUSES);
        return found.stream().map(RideResponse::from).toList();
    }

    private static CrudException badRequest(String message) {
        return new CrudException(HttpStatus.BAD_REQUEST, message);
    }

    public List<RideResponse> getDriverRides(Long driverId) {
        return rides.findByDriverIdOrderByDepartureTimeDesc(driverId).stream().map(RideResponse::from).toList();
    }

    public record Stats(Long driverId, long active, long completed, long cancelled) {}

    public Stats getStats(Long driverId) {
        return new Stats(driverId, rides.countByDriverIdAndStatus(driverId, RideStatus.PUBLISHED)
                + rides.countByDriverIdAndStatus(driverId, RideStatus.FULL),
                rides.countByDriverIdAndStatus(driverId, RideStatus.COMPLETED),
                rides.countByDriverIdAndStatus(driverId, RideStatus.CANCELLED));
    }
}
