package tn.campusride.ride.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.campusride.ride.entity.Ride;
import tn.campusride.ride.entity.RideStatus;

@Profile("crud")
public interface RideRepository extends JpaRepository<Ride, Long>, JpaSpecificationExecutor<Ride> {

    List<Ride> findByDriverIdOrderByDepartureTimeDesc(Long driverId);

    /** Charge le trajet et ses deux villes en une requete (les villes sont LAZY). */
    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    Optional<Ride> findWithCitiesById(Long id);

    /** Lecture groupee (Payment, Review) : une seule requete pour plusieurs trajets. */
    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    List<Ride> findWithCitiesByIdInOrderByIdAsc(Collection<Long> ids);

    /** Trajets non clotures d'un conducteur (User U-B1). */
    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    List<Ride> findByDriverIdAndStatusInOrderByDepartureTimeAsc(Long driverId, Collection<RideStatus> statuses);

    /** Trajets non clotures utilisant un vehicule (Vehicle & Driver V-S2). */
    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    List<Ride> findByVehicleIdAndStatusInOrderByDepartureTimeAsc(Long vehicleId, Collection<RideStatus> statuses);

    /**
     * Reservation atomique (regle de gestion) : ne decremente que s'il reste assez de places.
     * Retourne 0 si le trajet est complet ou non PUBLISHED -> le service repond 409 RIDE_FULL.
     * Le statut est affecte en premier : MySQL evalue les SET de gauche a droite.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Ride r
               set r.status = case when r.availableSeats = :n
                                   then tn.campusride.ride.entity.RideStatus.FULL
                                   else r.status end,
                   r.availableSeats = r.availableSeats - :n
             where r.id = :id
               and r.status = tn.campusride.ride.entity.RideStatus.PUBLISHED
               and r.availableSeats >= :n
            """)
    int reserveSeats(@Param("id") Long id, @Param("n") int n);

    /** Liberation atomique : ne depasse jamais totalSeats et repasse a PUBLISHED. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Ride r
               set r.availableSeats = r.availableSeats + :n,
                   r.status = tn.campusride.ride.entity.RideStatus.PUBLISHED
             where r.id = :id
               and r.status in (tn.campusride.ride.entity.RideStatus.PUBLISHED,
                                tn.campusride.ride.entity.RideStatus.FULL)
               and r.availableSeats + :n <= r.totalSeats
            """)
    int releaseSeats(@Param("id") Long id, @Param("n") int n);
}
