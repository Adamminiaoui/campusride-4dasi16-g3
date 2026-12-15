package tn.campusride.booking.service;

import java.util.List;
import java.util.Objects;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.booking.dto.EligibilityResponse;
import tn.campusride.booking.dto.EligibilityResponse.Reason;
import tn.campusride.booking.dto.EligibilityResponse.Role;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.repository.BookingRepository;

/**
 * Leaf endpoint for Review (W-S1), rule D4: it reads booking_db only and calls no other service.
 * A review is allowed between the driver of a ride and one of its passengers, in either direction,
 * once that passenger's booking is COMPLETED (set by B-S2 after the departure).
 */
@Profile("crud")
@Service
public class EligibilityService {
    private final BookingRepository bookings;

    public EligibilityService(BookingRepository bookings) {
        this.bookings = bookings;
    }

    @Transactional(readOnly = true)
    public EligibilityResponse check(Long rideId, Long authorId, Long targetId) {
        List<Booking> rideBookings = bookings.findByRideId(rideId);
        // Every booking of a ride stores the same driver; without a booking, nobody took part in the ride.
        Long driverId = rideBookings.isEmpty() ? null : rideBookings.get(0).getDriverId();
        Role authorRole = roleOf(authorId, driverId, rideBookings);
        Role targetRole = roleOf(targetId, driverId, rideBookings);

        if (authorId.equals(targetId)) {
            return EligibilityResponse.no(rideId, authorRole, targetRole, Reason.SAME_USER);
        }
        if (authorRole == null || targetRole == null) {
            return EligibilityResponse.no(rideId, authorRole, targetRole, Reason.NOT_PARTICIPANT);
        }
        if (authorRole == Role.PASSENGER && targetRole == Role.PASSENGER) {
            return EligibilityResponse.no(rideId, authorRole, targetRole, Reason.PASSENGER_TO_PASSENGER);
        }
        Long passengerId = authorRole == Role.PASSENGER ? authorId : targetId;
        BookingStatus status = bestStatus(passengerId, rideBookings);
        return switch (status) {
            case COMPLETED -> EligibilityResponse.yes(rideId, authorRole, targetRole);
            case CANCELLED -> EligibilityResponse.no(rideId, authorRole, targetRole, Reason.BOOKING_CANCELLED);
            case PENDING, CONFIRMED -> EligibilityResponse.no(rideId, authorRole, targetRole, Reason.BOOKING_NOT_COMPLETED);
        };
    }

    private static Role roleOf(Long userId, Long driverId, List<Booking> rideBookings) {
        if (Objects.equals(userId, driverId)) {
            return Role.DRIVER;
        }
        return rideBookings.stream().anyMatch(b -> b.getPassengerId().equals(userId)) ? Role.PASSENGER : null;
    }

    /** A passenger may have several bookings on one ride (for example one cancelled, then a new one). */
    private static BookingStatus bestStatus(Long passengerId, List<Booking> rideBookings) {
        List<BookingStatus> statuses = rideBookings.stream()
            .filter(b -> b.getPassengerId().equals(passengerId)).map(Booking::getStatus).toList();
        if (statuses.contains(BookingStatus.COMPLETED)) return BookingStatus.COMPLETED;
        if (statuses.contains(BookingStatus.CONFIRMED)) return BookingStatus.CONFIRMED;
        if (statuses.contains(BookingStatus.PENDING)) return BookingStatus.PENDING;
        return BookingStatus.CANCELLED;
    }
}
