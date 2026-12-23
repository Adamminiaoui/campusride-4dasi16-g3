package tn.campusride.booking.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.booking.dto.BookingResponse;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.exception.CrudException;
import tn.campusride.booking.repository.BookingRepository;

/** Lectures pour les autres services. Ne lit que booking_db (regle D4 : jamais de rappel vers l'appelant). */
@Profile("crud")
@Service
@Transactional(readOnly = true)
public class BookingQueryService {
    public record RideCount(Long rideId, int count, int seats) {}
    public record DriverStats(Long driverId, long total, long confirmed, long completed, long cancelled) {}
    private final BookingRepository bookings;

    public BookingQueryService(BookingRepository bookings) { this.bookings = bookings; }

    public List<BookingResponse> active(Long userId) {
        return map(bookings.findByPassengerIdAndStatusInOrderByCreatedAtDesc(userId, BookingLifecycle.ACTIVE));
    }

    public List<BookingResponse> byUser(Long userId, BookingStatus status) {
        return map(status == null ? bookings.findByPassengerIdOrderByCreatedAtDesc(userId)
                : bookings.findByPassengerIdAndStatusInOrderByCreatedAtDesc(userId, List.of(status)));
    }

    public List<BookingResponse> participants(Long rideId) {
        return map(bookings.findByRideIdAndStatusInOrderById(rideId, List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED)));
    }

    public RideCount count(Long rideId, BookingStatus status) {
        List<Booking> found = bookings.findByRideIdAndStatusInOrderById(rideId,
                status == null ? BookingLifecycle.ACTIVE : List.of(status));
        return new RideCount(rideId, found.size(), found.stream().mapToInt(Booking::getSeats).sum());
    }

    public List<BookingResponse> byDriver(Long driverId) { return map(bookings.findByDriverId(driverId)); }

    public DriverStats driverStats(Long driverId) {
        List<Booking> all = bookings.findByDriverId(driverId);
        return new DriverStats(driverId, all.size(), count(all, BookingStatus.CONFIRMED),
                count(all, BookingStatus.COMPLETED), count(all, BookingStatus.CANCELLED));
    }

    /** Du jour from inclus au jour to inclus. */
    public Map<String, Long> stats(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new CrudException(HttpStatus.BAD_REQUEST, "to doit suivre from.");
        Map<String, Long> result = new LinkedHashMap<>();
        for (BookingStatus status : BookingStatus.values()) result.put(status.name(), 0L);
        bookings.countByStatus(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
                .forEach(row -> result.put(row.getStatus().name(), row.getTotal()));
        return result;
    }

    private static long count(List<Booking> all, BookingStatus status) {
        return all.stream().filter(b -> b.getStatus() == status).count();
    }

    private static List<BookingResponse> map(List<Booking> found) { return found.stream().map(BookingResponse::from).toList(); }
}
