package tn.campusride.ride.service;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.RideRepository;

/** Lectures de trajets. Ne lit que ride_db et n'appelle aucun service : endpoints "feuilles" (regle D4). */
@Profile("crud")
@Service
@Transactional(readOnly = true)
public class RideQueryService {
    private final RideRepository rides;

    public RideQueryService(RideRepository rides) { this.rides = rides; }

    public RideResponse getRide(Long id) {
        return rides.findWithCitiesById(id)
                .map(RideResponse::from)
                .orElseThrow(() -> new CrudException(HttpStatus.NOT_FOUND, "Trajet introuvable : " + id));
    }
}
