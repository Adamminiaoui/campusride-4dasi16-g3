package tn.campusride.booking.repository;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import java.util.Collection;
import java.util.List;

@Profile("crud")
public interface BookingRepository extends JpaRepository<Booking, Long> {
    // Verrou de ligne compatible MySQL 8 et MariaDB fourni par XAMPP.
    @Query(value = "select * from bookings where id = :id for update", nativeQuery = true)
    Optional<Booking> findForUpdate(@Param("id") Long id);
    List<Booking> findByRideId(Long rideId);
    boolean existsByRideIdAndPassengerIdAndStatusIn(Long rideId, Long passengerId, Collection<BookingStatus> statuses);

    List<Booking> findByPassengerIdOrderByCreatedAtDesc(Long passengerId);
    List<Booking> findByPassengerIdAndStatusInOrderByCreatedAtDesc(Long passengerId, Collection<BookingStatus> statuses);
    List<Booking> findByRideIdAndStatusInOrderById(Long rideId, Collection<BookingStatus> statuses);
    List<Booking> findByDriverId(Long driverId);

    interface StatusCount { BookingStatus getStatus(); long getTotal(); }
    @Query("select b.status as status, count(b) as total from Booking b where b.createdAt >= :from and b.createdAt < :to group by b.status")
    List<StatusCount> countByStatus(@Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to);
}
