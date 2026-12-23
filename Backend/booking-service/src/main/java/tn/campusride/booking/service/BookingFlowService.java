package tn.campusride.booking.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.booking.client.payment.PaymentClient;
import tn.campusride.booking.client.payment.PaymentCommand;
import tn.campusride.booking.client.payment.PaymentException;
import tn.campusride.booking.client.payment.PaymentInfo;
import tn.campusride.booking.client.ride.RideClient;
import tn.campusride.booking.client.ride.RideException;
import tn.campusride.booking.client.ride.RideInfo;
import tn.campusride.booking.dto.BookingCreatedResponse;
import tn.campusride.booking.dto.BookingResponse;
import tn.campusride.booking.dto.CreateBookingRequest;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.entity.BookingStatusHistory;
import tn.campusride.booking.exception.CrudException;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.booking.repository.BookingStatusHistoryRepository;

/**
 * B-B1, book and pay (Ride + Payment), with compensation:
 * <ol>
 *   <li>Ride checks: exists, still open, not departed, passenger is not the driver; no active booking already.</li>
 *   <li>Booking saved as PENDING; price = seats x Ride's price (never from the request).</li>
 *   <li>Seats reserved in Ride; RIDE_FULL gives 409 and the booking is CANCELLED.</li>
 *   <li>Payment: success gives CONFIRMED. A refusal (402, 403, 404) or Payment down gives the seats back,
 *       the booking is CANCELLED and the same status is returned. When the charge is UNCERTAIN, nothing is
 *       undone: the booking stays PENDING with its seats, so a paid passenger never loses the seat.</li>
 * </ol>
 * No transaction spans the remote calls: each local step is committed on its own.
 */
@Profile("crud")
@Service
public class BookingFlowService {

    private static final Logger log = LoggerFactory.getLogger(BookingFlowService.class);
    /** Ride statuses that refuse new bookings (Ride's status names: A CONFIRMER). */
    private static final Set<String> CLOSED_RIDE = Set.of("CANCELLED", "COMPLETED", "IN_PROGRESS", "FINISHED");
    private static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookings;
    private final BookingStatusHistoryRepository histories;
    private final RideClient rides;
    private final PaymentClient payments;
    private final TransactionTemplate tx;
    private final BookingLifecycle lifecycle;

    public BookingFlowService(BookingRepository bookings, BookingStatusHistoryRepository histories,
                              RideClient rides, PaymentClient payments, TransactionTemplate tx, BookingLifecycle lifecycle) {
        this.lifecycle = lifecycle;
        this.bookings = bookings;
        this.histories = histories;
        this.rides = rides;
        this.payments = payments;
        this.tx = tx;
    }

    public BookingCreatedResponse book(Long passengerId, CreateBookingRequest request) {
        int seats = request.seats();
        RideInfo ride = rides.get(request.rideId());
        checkBookable(ride, passengerId);
        if (bookings.existsByRideIdAndPassengerIdAndStatusIn(ride.id(), passengerId, ACTIVE)) {
            throw new CrudException(HttpStatus.CONFLICT, "Vous avez deja une reservation active sur ce trajet.");
        }
        BigDecimal amount = ride.pricePerSeat().multiply(BigDecimal.valueOf(seats)).setScale(2, RoundingMode.HALF_UP);
        Long bookingId = createPending(ride, passengerId, seats, amount);
        log.info("Booking {} PENDING: passenger {}, ride {}, {} seat(s), {}", bookingId, passengerId, ride.id(), seats, amount);

        try {
            rides.reserveSeats(ride.id(), seats);
        } catch (RideException ex) {
            changeStatus(bookingId, BookingStatus.CANCELLED, passengerId);
            log.info("Booking {} CANCELLED: seats not reserved ({})", bookingId, ex.getReason());
            throw ex;
        }

        PaymentInfo payment;
        try {
            payment = payments.pay(new PaymentCommand(bookingId, passengerId, ride.id(), amount, request.cardNumber()));
        } catch (PaymentException ex) {
            if (ex.getReason() == PaymentException.Reason.UNCERTAIN) {
                log.error("Booking {} left PENDING with its seats: payment state unknown", bookingId);
                throw ex;
            }
            releaseSeats(ride.id(), seats, bookingId);
            changeStatus(bookingId, BookingStatus.CANCELLED, passengerId);
            log.info("Booking {} CANCELLED: payment failed ({})", bookingId, ex.getReason());
            throw ex;
        }

        Booking confirmed = lifecycle.confirm(bookingId, passengerId);
        if (confirmed.getStatus() != BookingStatus.CONFIRMED) {
            // Trajet annule pendant le paiement : le lifecycle a deja demande le remboursement.
            throw new CrudException(HttpStatus.CONFLICT, "Le trajet vient d'etre annule. Le remboursement est en cours.");
        }
        log.info("Booking {} CONFIRMED: payment {}", bookingId, payment.id());
        return new BookingCreatedResponse(BookingResponse.from(confirmed),
                new BookingCreatedResponse.PaymentSummary(payment.id(), payment.status(), payment.cardLast4()));
    }

    private void checkBookable(RideInfo ride, Long passengerId) {
        if (ride.status() != null && CLOSED_RIDE.contains(ride.status())) {
            throw new CrudException(HttpStatus.CONFLICT, "Ce trajet n'accepte plus de reservation (" + ride.status() + ").");
        }
        if (ride.departureTime() != null && !ride.departureTime().isAfter(LocalDateTime.now())) {
            throw new CrudException(HttpStatus.CONFLICT, "Ce trajet est deja parti.");
        }
        if (ride.driverId().equals(passengerId)) {
            throw new CrudException(HttpStatus.CONFLICT, "Un conducteur ne peut pas reserver son propre trajet.");
        }
    }

    private Long createPending(RideInfo ride, Long passengerId, int seats, BigDecimal amount) {
        return tx.execute(status -> {
            Booking booking = new Booking();
            booking.setRideId(ride.id());
            booking.setDriverId(ride.driverId());
            booking.setPassengerId(passengerId);
            booking.setSeats(seats);
            booking.setTotalPrice(amount);
            booking.setStatus(BookingStatus.PENDING);
            booking.setCreatedAt(now());
            booking.setDepartureTime(ride.departureTime());
            bookings.save(booking);
            addHistory(booking, null, BookingStatus.PENDING, passengerId);
            return booking.getId();
        });
    }

    private Booking changeStatus(Long bookingId, BookingStatus newStatus, Long changedBy) {
        return tx.execute(status -> {
            Booking booking = bookings.findById(bookingId).orElseThrow();
            BookingStatus previous = booking.getStatus();
            booking.setStatus(newStatus);
            addHistory(booking, previous, newStatus, changedBy);
            return booking;
        });
    }

    private void addHistory(Booking booking, BookingStatus previous, BookingStatus next, Long changedBy) {
        BookingStatusHistory history = new BookingStatusHistory();
        history.setBooking(booking);
        history.setPreviousStatus(previous);
        history.setNewStatus(next);
        history.setChangedBy(changedBy);
        history.setChangedAt(now());
        histories.save(history);
    }

    private void releaseSeats(Long rideId, int seats, Long bookingId) {
        try {
            rides.releaseSeats(rideId, seats);
        } catch (RideException ex) {
            log.error("Booking {}: {} seat(s) of ride {} could not be given back ({}); release them by hand",
                    bookingId, seats, rideId, ex.getReason());
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
