package tn.campusride.ride.repository;

import java.time.LocalDateTime;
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

    /** R-S1 : premier trajet non cloture du conducteur qui part dans l'intervalle [from, to] (chevauchement). */
    Optional<Ride> findFirstByDriverIdAndStatusInAndDepartureTimeBetweenOrderByDepartureTimeAsc(
            Long driverId, Collection<RideStatus> statuses, LocalDateTime from, LocalDateTime to);

    /**
     * Reservation atomique (regle de gestion) : ne decremente que s'il reste assez de places.
     * Retourne 0 si le trajet est complet, non PUBLISHED ou deja parti -> le service repond 409.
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
               and r.departureTime > :now
            """)
    int reserveSeats(@Param("id") Long id, @Param("n") int n, @Param("now") LocalDateTime now);

    /**
     * Passage atomique a CANCELLED ou COMPLETED, seulement depuis un trajet non cloture.
     * Pas de SELECT ... FOR UPDATE : cette syntaxe differe entre MySQL et MariaDB (XAMPP).
     * Pour COMPLETED, la condition sur l'heure de depart est verifiee dans la meme requete.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Ride r
               set r.status = :target
             where r.id = :id
               and r.driverId = :driverId
               and r.status in (tn.campusride.ride.entity.RideStatus.PUBLISHED,
                                tn.campusride.ride.entity.RideStatus.FULL)
               and (:target <> tn.campusride.ride.entity.RideStatus.COMPLETED or r.departureTime <= :now)
            """)
    int closeRide(@Param("id") Long id, @Param("driverId") Long driverId,
                  @Param("target") RideStatus target, @Param("now") LocalDateTime now);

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

    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    List<Ride> findTop50ByStatusInAndDepartureAnnouncedFalseAndDepartureTimeBetweenOrderByDepartureTimeAsc(
            Collection<RideStatus> statuses, LocalDateTime from, LocalDateTime to);

    /** Une seule instance de Ride obtient 1 : l'evenement n'est donc publie qu'une fois. */
    @Modifying
    @Query("update Ride r set r.departureAnnounced = true where r.id = :id and r.departureAnnounced = false")
    int markAnnounced(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Ride r where r.id = :id")
    Optional<Ride> findForUpdate(@Param("id") Long id);

    long countByDriverIdAndStatus(Long driverId, RideStatus status);

    @EntityGraph(attributePaths = {"departureCity", "destinationCity"})
    @Query("""
            select r from Ride r
             where r.status = tn.campusride.ride.entity.RideStatus.PUBLISHED and r.departureTime > :now
               and (:from is null or r.departureCity.id = :from) and (:to is null or r.destinationCity.id = :to)
               and (:start is null or r.departureTime >= :start) and (:end is null or r.departureTime < :end)
               and (:maxPrice is null or r.pricePerSeat <= :maxPrice) and r.availableSeats >= :minSeats
             order by r.departureTime""")
    List<Ride> search(@Param("now") LocalDateTime now, @Param("from") Long from, @Param("to") Long to,
                      @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                      @Param("maxPrice") java.math.BigDecimal maxPrice, @Param("minSeats") int minSeats,
                      org.springframework.data.domain.Limit limit);
}
