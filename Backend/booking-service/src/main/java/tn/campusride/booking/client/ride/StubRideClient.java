package tn.campusride.booking.client.ride;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fake Ride used until ride-service exposes its internal endpoints. In memory, never registered in Eureka,
 * reset on every restart. Rides:
 * 2 = bookable (driver 4, 5.000 per seat, 10 seats, tomorrow) ·
 * 3 = already departed · 4 = full · 5 = cancelled ·
 * 6, 7, 8 = more bookable rides (drivers 1, 2, 6) so one passenger can book several rides.
 * Switch off with booking.ride.client=rest once the real client exists.
 */
@Component
@ConditionalOnProperty(name = "booking.ride.client", havingValue = "stub")
public class StubRideClient implements RideClient {

    private static final Logger log = LoggerFactory.getLogger(StubRideClient.class);

    private record StubRide(RideInfo info, AtomicInteger available) {}

    private final Map<Long, StubRide> rides = new ConcurrentHashMap<>();

    @PostConstruct
    void announce() {
        reset();
        log.warn("FAKE Ride client active (booking.ride.client=stub): rides 2 to 8 exist only inside Booking");
    }

    /** Puts every fake ride back to its initial state (also used by the tests). */
    public final void reset() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        rides.clear();
        add(2L, 4L, "5.000", 10, 10, now.plusDays(1), "SCHEDULED");
        add(3L, 4L, "5.000", 3, 3, now.minusHours(2), "SCHEDULED");
        add(4L, 5L, "8.500", 2, 0, now.plusDays(1), "SCHEDULED");
        add(5L, 6L, "4.000", 4, 4, now.plusDays(2), "CANCELLED");
        add(6L, 1L, "6.000", 4, 4, now.plusDays(2), "SCHEDULED");
        add(7L, 2L, "3.500", 6, 6, now.plusDays(3), "SCHEDULED");
        add(8L, 6L, "7.000", 3, 3, now.plusDays(4), "SCHEDULED");
    }

    private void add(long id, long driverId, String price, int total, int available, LocalDateTime departure, String status) {
        RideInfo info = new RideInfo(id, driverId, new BigDecimal(price), total, available, departure, status);
        rides.put(id, new StubRide(info, new AtomicInteger(available)));
    }

    @Override
    public RideInfo get(Long rideId) {
        StubRide ride = rides.get(rideId);
        if (ride == null) throw new RideException(RideException.Reason.NOT_FOUND, "Trajet introuvable : " + rideId);
        RideInfo info = ride.info();
        return new RideInfo(info.id(), info.driverId(), info.pricePerSeat(), info.totalSeats(),
                ride.available().get(), info.departureTime(), info.status());
    }

    @Override
    public void reserveSeats(Long rideId, int seats) {
        StubRide ride = rides.get(rideId);
        if (ride == null) throw new RideException(RideException.Reason.NOT_FOUND, "Trajet introuvable : " + rideId);
        int left;
        do {
            left = ride.available().get();
            if (left < seats) {
                throw new RideException(RideException.Reason.FULL,
                        "Places insuffisantes sur ce trajet : " + left + " restante(s).");
            }
        } while (!ride.available().compareAndSet(left, left - seats));
    }

    @Override
    public void releaseSeats(Long rideId, int seats) {
        StubRide ride = rides.get(rideId);
        if (ride == null) throw new RideException(RideException.Reason.NOT_FOUND, "Trajet introuvable : " + rideId);
        ride.available().updateAndGet(left -> Math.min(ride.info().totalSeats(), left + seats));
    }

    @Override
    public void complete(Long rideId, Long driverId) {
        RideInfo info = get(rideId);
        if (info.departureTime().isAfter(LocalDateTime.now())) {
            throw new RideException(RideException.Reason.CONFLICT, "Le trajet n'est pas encore parti.");
        }
    }
}
