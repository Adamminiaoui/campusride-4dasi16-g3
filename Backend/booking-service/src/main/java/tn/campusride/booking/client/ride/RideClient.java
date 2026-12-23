package tn.campusride.booking.client.ride;

/**
 * Ride's internal endpoints used by Booking (team contract):
 * GET /internal/rides/{id}, PUT /internal/rides/{id}/seats (reserve -n / release +n, 409 RIDE_FULL).
 */
public interface RideClient {

    /** @throws RideException NOT_FOUND or UNAVAILABLE */
    RideInfo get(Long rideId);

    /** Atomic on Ride's side: two bookings of the last seat cannot both succeed. @throws RideException FULL */
    void reserveSeats(Long rideId, int seats);

    /** Gives seats back (failed payment, cancellation). */
    void releaseSeats(Long rideId, int seats);

    /** B-S2 : PUT /internal/rides/{id}/status, COMPLETED. @throws RideException CONFLICT si le trajet n'est pas parti */
    void complete(Long rideId, Long driverId);
}
