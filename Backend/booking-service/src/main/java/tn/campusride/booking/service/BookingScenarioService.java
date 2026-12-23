package tn.campusride.booking.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tn.campusride.booking.client.payment.PaymentClient;
import tn.campusride.booking.client.payment.PaymentException;
import tn.campusride.booking.client.ride.RideClient;
import tn.campusride.booking.client.ride.RideException;
import tn.campusride.booking.dto.BookingResponse;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.exception.CrudException;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;

/** B-S1 (passagers + User), B-S2 (cloture + Ride) et B-B2 (annulation + Ride + Payment). */
@Profile("crud")
@Service
public class BookingScenarioService {
    public record Contact(Long id, String fullName, String email) {}
    public record Passenger(BookingResponse booking, Contact contact) {}
    public record RideBookings(Long rideId, List<Passenger> passengers, List<String> unavailableSections) {}
    public record CompletedRide(Long rideId, String status, int completedBookings) {}
    /** refund : REFUNDED, NOT_PAID, ou PENDING quand Payment remboursera en recevant l'evenement. */
    public record Cancellation(BookingResponse booking, boolean seatsReleased, String refund) {}

    private static final Logger log = LoggerFactory.getLogger(BookingScenarioService.class);
    private final BookingRepository bookings;
    private final BookingLifecycle lifecycle;
    private final RideClient rides;
    private final PaymentClient payments;
    private final ServiceCaller user;
    private final Duration cancelDeadline;

    public BookingScenarioService(BookingRepository bookings, BookingLifecycle lifecycle, RideClient rides,
                                  PaymentClient payments, @LoadBalanced RestClient.Builder http,
                                  @Value("${booking.cancel-deadline:2h}") Duration cancelDeadline) {
        this.bookings = bookings;
        this.lifecycle = lifecycle;
        this.rides = rides;
        this.payments = payments;
        this.user = new ServiceCaller(http, "user-service");
        this.cancelDeadline = cancelDeadline;
    }

    public List<BookingResponse> mine(Long passengerId) {
        return bookings.findByPassengerIdOrderByCreatedAtDesc(passengerId).stream().map(BookingResponse::from).toList();
    }

    public RideBookings rideBookings(Long rideId, Long driverId) {
        List<Booking> found = bookings.findByRideId(rideId);
        if (found.stream().anyMatch(b -> !b.getDriverId().equals(driverId))) throw notDriver();
        List<Passenger> passengers = new ArrayList<>();
        boolean userDown = false;
        for (Booking booking : found) {
            Contact contact = null;
            // Les coordonnees ne servent qu'aux voyages en cours ; une panne de User n'est pas attendue N fois.
            if (!userDown && booking.getStatus() != BookingStatus.CANCELLED) {
                try {
                    contact = user.get(Contact.class, "/internal/users/{id}/contact", booking.getPassengerId());
                } catch (RemoteException ex) {
                    userDown = ex.isUnavailable();
                }
            }
            passengers.add(new Passenger(BookingResponse.from(booking), contact));
        }
        return new RideBookings(rideId, passengers, userDown ? List.of("user") : List.of());
    }

    public CompletedRide completeRide(Long rideId, Long driverId) {
        if (!rides.get(rideId).driverId().equals(driverId)) throw notDriver();
        rides.complete(rideId, driverId);
        return new CompletedRide(rideId, "COMPLETED", lifecycle.completeRide(rideId, driverId));
    }

    public Cancellation cancel(Long id, Long passengerId) {
        Booking booking = bookings.findById(id)
                .orElseThrow(() -> new CrudException(HttpStatus.NOT_FOUND, "Reservation introuvable : " + id));
        if (!booking.getPassengerId().equals(passengerId)) {
            throw new CrudException(HttpStatus.FORBIDDEN, "Cette reservation n'est pas la votre.");
        }
        if (!BookingLifecycle.ACTIVE.contains(booking.getStatus())) throw closed(booking.getStatus());
        LocalDateTime departure = booking.getDepartureTime();
        if (booking.isDepartureLocked() || departure != null && !LocalDateTime.now().plus(cancelDeadline).isBefore(departure)) {
            throw new CrudException(HttpStatus.CONFLICT, "Trop tard : l'annulation est possible jusqu'a "
                    + cancelDeadline.toHours() + " h avant le depart.");
        }
        // L'annulation locale passe en premier : une seule demande simultanee obtient true.
        if (!lifecycle.cancel(id, passengerId)) throw closed(bookings.findById(id).orElseThrow().getStatus());

        boolean seatsReleased = releaseSeats(booking);
        String refund = refund(id);
        // Filet de securite : ce qui n'a pas pu etre fait maintenant le sera a la reception de l'evenement.
        lifecycle.announceCancelled(id, "PASSENGER_CANCELLED", !seatsReleased);
        return new Cancellation(BookingResponse.from(bookings.findById(id).orElseThrow()), seatsReleased, refund);
    }

    private boolean releaseSeats(Booking booking) {
        try {
            rides.releaseSeats(booking.getRideId(), booking.getSeats());
            return true;
        } catch (RideException ex) {
            log.warn("Reservation {} : places a rendre plus tard ({})", booking.getId(), ex.getReason());
            return false;
        }
    }

    private String refund(Long bookingId) {
        try {
            payments.refund(bookingId, "PASSENGER_CANCELLED");
            return "REFUNDED";
        } catch (PaymentException ex) {
            log.warn("Reservation {} : remboursement non immediat ({})", bookingId, ex.getReason());
            return ex.getStatus() == HttpStatus.NOT_FOUND ? "NOT_PAID" : "PENDING";
        }
    }

    private static CrudException closed(BookingStatus status) {
        return new CrudException(HttpStatus.CONFLICT, "Reservation deja " + status + ".");
    }

    private static CrudException notDriver() {
        return new CrudException(HttpStatus.FORBIDDEN, "Seul le conducteur de ce trajet y a acces.");
    }
}
