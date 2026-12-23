package tn.campusride.booking.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.booking.entity.Booking;
import tn.campusride.booking.entity.BookingStatus;
import tn.campusride.booking.entity.BookingStatusHistory;
import tn.campusride.booking.repository.BookingRepository;
import tn.campusride.booking.repository.BookingStatusHistoryRepository;
import tn.campusride.common.events.EventPublisher;

/**
 * Changements de statut et evenements B-A3, dans la meme transaction. Aucun appel reseau ici.
 * La ligne est verrouillee : une annulation et une confirmation simultanees ne s'ecrasent pas.
 */
@Profile("crud")
@Service
@Transactional
public class BookingLifecycle {
    public static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);
    private final BookingRepository bookings;
    private final BookingStatusHistoryRepository histories;
    private final EventPublisher events;

    public BookingLifecycle(BookingRepository bookings, BookingStatusHistoryRepository histories, EventPublisher events) {
        this.bookings = bookings;
        this.histories = histories;
        this.events = events;
    }

    /** Apres paiement. Si la reservation a ete annulee entre-temps, demande le remboursement et la rend telle quelle. */
    public Booking confirm(Long id, Long actor) {
        Booking booking = bookings.findForUpdate(id).orElseThrow();
        if (booking.getStatus() == BookingStatus.PENDING) {
            change(booking, BookingStatus.CONFIRMED, actor);
            booking.setPaymentStatus("PAID");
            events.publish("BookingConfirmed", "booking.confirmed.v1", data(booking));
        } else if (booking.getStatus() == BookingStatus.CANCELLED) {
            announceCancelled(booking, "CANCELLED_DURING_PAYMENT", false);
        }
        return booking;
    }

    /** @return false si la reservation n'etait plus active (rien n'est change) */
    public boolean cancel(Long id, Long actor) {
        Booking booking = bookings.findForUpdate(id).orElseThrow();
        if (!ACTIVE.contains(booking.getStatus())) return false;
        change(booking, BookingStatus.CANCELLED, actor);
        return true;
    }

    /** releaseSeats = vrai quand Ride doit encore rendre les places en recevant l'evenement. */
    public void announceCancelled(Long id, String reason, boolean releaseSeats) {
        announceCancelled(bookings.findById(id).orElseThrow(), reason, releaseSeats);
    }

    public void cancelAndAnnounce(Long id, Long actor, String reason, boolean releaseSeats) {
        if (cancel(id, actor)) announceCancelled(id, reason, releaseSeats);
    }

    /** Reservations confirmees du trajet : COMPLETED. Rejouable. */
    public int completeRide(Long rideId, Long driverId) {
        int completed = 0;
        for (Booking found : bookings.findByRideIdAndStatusInOrderById(rideId, List.of(BookingStatus.CONFIRMED))) {
            Booking booking = bookings.findForUpdate(found.getId()).orElseThrow();
            if (booking.getStatus() != BookingStatus.CONFIRMED) continue;
            change(booking, BookingStatus.COMPLETED, driverId);
            Map<String, Object> data = data(booking);
            data.put("completedAt", java.time.Instant.now().truncatedTo(ChronoUnit.MILLIS).toString());
            events.publish("BookingCompleted", "booking.completed.v1", data);
            completed++;
        }
        return completed;
    }

    private void announceCancelled(Booking booking, String reason, boolean releaseSeats) {
        Map<String, Object> data = data(booking);
        data.put("reason", reason);
        data.put("releaseSeats", releaseSeats);
        events.publish("BookingCancelled", "booking.cancelled.v1", data);
    }

    private void change(Booking booking, BookingStatus next, Long actor) {
        BookingStatusHistory history = new BookingStatusHistory();
        history.setBooking(booking);
        history.setPreviousStatus(booking.getStatus());
        history.setNewStatus(next);
        history.setChangedBy(actor);
        history.setChangedAt(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        histories.save(history);
        booking.setStatus(next);
    }

    private static Map<String, Object> data(Booking booking) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", booking.getId());
        data.put("rideId", booking.getRideId());
        data.put("driverId", booking.getDriverId());
        data.put("passengerId", booking.getPassengerId());
        data.put("seats", booking.getSeats());
        data.put("totalPrice", booking.getTotalPrice());
        data.put("status", booking.getStatus().name());
        return data;
    }
}
