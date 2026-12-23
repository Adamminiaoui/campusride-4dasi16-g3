package tn.campusride.booking.dto;

/**
 * Answer of GET /internal/bookings/eligibility (contract proposed by Booking, to record in docs/CONTRATS.md).
 * Always returned with 200: the caller (Review) decides what to do. Roles are null when the person
 * has no link with the ride; reason is null when eligible is true.
 */
public record EligibilityResponse(boolean eligible, Long rideId, Role authorRole, Role targetRole, Reason reason) {
    public enum Role { PASSENGER, DRIVER }

    public enum Reason {
        /** Author and target are the same person. */
        SAME_USER,
        /** Author or target did not take part in this ride (or the ride has no booking). */
        NOT_PARTICIPANT,
        /** Both are passengers of the ride: passenger-to-passenger reviews are not allowed (A CONFIRMER). */
        PASSENGER_TO_PASSENGER,
        /** The passenger's booking is still PENDING or CONFIRMED: the ride is not finished. */
        BOOKING_NOT_COMPLETED,
        /** The passenger's only booking on this ride was cancelled. */
        BOOKING_CANCELLED
    }

    public static EligibilityResponse yes(Long rideId, Role author, Role target) {
        return new EligibilityResponse(true, rideId, author, target, null);
    }

    public static EligibilityResponse no(Long rideId, Role author, Role target, Reason reason) {
        return new EligibilityResponse(false, rideId, author, target, reason);
    }
}
