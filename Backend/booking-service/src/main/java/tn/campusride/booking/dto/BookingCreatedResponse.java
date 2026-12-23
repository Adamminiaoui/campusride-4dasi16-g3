package tn.campusride.booking.dto;

/** Answer of POST /api/bookings: the confirmed booking and its payment (only the last 4 card digits). */
public record BookingCreatedResponse(BookingResponse booking, PaymentSummary payment) {

    public record PaymentSummary(Long id, String status, String cardLast4) {}
}
