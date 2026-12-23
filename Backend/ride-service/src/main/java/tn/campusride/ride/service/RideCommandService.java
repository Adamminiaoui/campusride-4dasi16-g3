package tn.campusride.ride.service;

import java.time.LocalDateTime;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.dto.SeatsRequest;
import tn.campusride.ride.dto.StatusRequest;
import tn.campusride.ride.events.RideEvents;
import tn.campusride.ride.entity.Ride;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.RideRepository;

/**
 * Ecritures demandees par Booking. Ride est seul proprietaire des places et du statut ;
 * ces endpoints restent des "feuilles" (regle D4) : ils n'appellent jamais Booking en retour.
 */
@Profile("crud")
@Service
@Transactional
public class RideCommandService {
    private final RideRepository rides;

    private final RideEvents events;
    public RideCommandService(RideRepository rides, RideEvents events) {
        this.rides = rides;
        this.events = events;
    }

    /** delta < 0 : reserver |delta| places ; delta > 0 : liberer delta places. */
    public RideResponse changeSeats(Long id, SeatsRequest request) {
        int delta = request.delta();
        if (delta == 0) throw error(HttpStatus.BAD_REQUEST, "delta doit etre different de 0 (negatif = reserver, positif = liberer).");
        return delta < 0 ? reserve(id, -delta) : release(id, delta);
    }

    private RideResponse reserve(Long id, int seats) {
        // Une seule requete UPDATE conditionnelle : deux reservations simultanees de la derniere place
        // ne peuvent pas reussir toutes les deux (MySQL verrouille la ligne pendant l'UPDATE).
        if (rides.reserveSeats(id, seats, LocalDateTime.now()) == 1) return read(id);

        // Echec : on relit pour expliquer pourquoi.
        Ride ride = rides.findById(id).orElseThrow(() -> notFound(id));
        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) {
            throw error(HttpStatus.CONFLICT, "RIDE_CLOSED : le trajet est " + ride.getStatus() + ", reservation impossible.");
        }
        if (!ride.getDepartureTime().isAfter(LocalDateTime.now())) {
            throw error(HttpStatus.CONFLICT, "RIDE_DEPARTED : le trajet est deja parti, reservation impossible.");
        }
        throw error(HttpStatus.CONFLICT, "RIDE_FULL : " + ride.getAvailableSeats() + " place(s) disponible(s), "
                + seats + " demandee(s).");
    }

    private RideResponse release(Long id, int seats) {
        if (rides.releaseSeats(id, seats) == 1) return read(id);

        Ride ride = rides.findById(id).orElseThrow(() -> notFound(id));
        // Trajet annule ou termine : les places n'ont plus de sens. On repond 200 sans rien changer,
        // pour que la compensation de Booking (rendre les places) ne tombe jamais en erreur.
        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) return read(id);
        throw error(HttpStatus.CONFLICT, "SEATS_OVERFLOW : liberer " + seats + " place(s) depasserait le total ("
                + ride.getAvailableSeats() + "/" + ride.getTotalSeats() + ").");
    }

    /**
     * Annulation ou cloture lancee par le conducteur via Booking.
     * Rejouable : la meme demande sur un trajet deja dans ce statut repond 200 sans effet.
     */
    public RideResponse changeStatus(Long id, StatusRequest request) {
        RideStatus target = request.status();
        if (target != RideStatus.CANCELLED && target != RideStatus.COMPLETED) {
            throw error(HttpStatus.BAD_REQUEST, "Seuls CANCELLED et COMPLETED sont acceptes. "
                    + "PUBLISHED et FULL sont geres par les places.");
        }
        // Une seule requete UPDATE conditionnelle (conducteur, statut non cloture, heure de depart pour COMPLETED) :
        // deux demandes simultanees ne peuvent pas appliquer deux statuts differents.
        if (rides.closeRide(id, request.driverId(), target, LocalDateTime.now()) == 1) {
            RideResponse closed = read(id);
            events.closed(closed);   // meme transaction : une demande rejouee ne republie rien
            return closed;
        }

        // Rien n'a change : on relit pour expliquer pourquoi.
        Ride ride = rides.findById(id).orElseThrow(() -> notFound(id));
        if (!ride.getDriverId().equals(request.driverId())) {
            throw error(HttpStatus.FORBIDDEN, "Seul le conducteur du trajet peut l'annuler ou le cloturer.");
        }
        if (ride.getStatus() == target) return read(id); // demande rejouee : 200 sans effet
        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) {
            throw error(HttpStatus.CONFLICT, "RIDE_CLOSED : le trajet est deja " + ride.getStatus() + ", statut definitif.");
        }
        throw error(HttpStatus.CONFLICT, "RIDE_NOT_DEPARTED : la cloture n'est possible qu'apres l'heure de depart ("
                + ride.getDepartureTime() + ").");
    }

    private RideResponse read(Long id) {
        return rides.findWithCitiesById(id).map(RideResponse::from).orElseThrow(() -> notFound(id));
    }

    private static CrudException notFound(Long id) {
        return error(HttpStatus.NOT_FOUND, "Trajet introuvable : " + id);
    }

    private static CrudException error(HttpStatus status, String message) {
        return new CrudException(status, message);
    }
}
