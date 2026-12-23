package tn.campusride.payment.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.entity.DriverEarning;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.repository.DriverEarningRepository;
import tn.campusride.payment.repository.PaymentRepository;

/** P-S2 (remboursement administrateur + Booking), P-B1 (gains + Ride + Booking), P-B2 (rapport + User + Booking + Ride). */
@Service
public class PaymentScenarioService {
    public record BookingInfo(Long id, String status) {}
    public record RideStats(Long driverId, long active, long completed, long cancelled) {}
    public record BookingStats(Long driverId, long total, long confirmed, long completed, long cancelled) {}
    public record EarningLine(Long bookingId, Long rideId, BigDecimal amount, LocalDateTime earnedAt, boolean refunded) {}
    public record Earnings(Long driverId, BigDecimal total, List<EarningLine> lines, RideStats rides, BookingStats bookings,
                           List<String> unavailableSections) {}
    public record UserInfo(Long id, String firstName, String lastName) {}
    public record RideInfo(Long id, String departureCity, String destinationCity, LocalDateTime departureTime) {}
    public record TopPayer(Long userId, String name, BigDecimal amount) {}
    public record TopRide(Long rideId, String route, BigDecimal amount) {}
    public record Report(LocalDate from, LocalDate to, int payments, BigDecimal collected, BigDecimal refunded, BigDecimal net,
                         List<TopPayer> topPayers, List<TopRide> topRides, Map<String, Long> bookings,
                         List<String> unavailableSections) {}

    private static final int TOP = 5;
    private static final ParameterizedTypeReference<List<RideInfo>> RIDES = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Long>> COUNTS = new ParameterizedTypeReference<>() {};

    private final PaymentService payments;
    private final PaymentRepository paymentRows;
    private final DriverEarningRepository earnings;
    private final ServiceCaller booking;
    private final ServiceCaller ride;
    private final ServiceCaller user;

    public PaymentScenarioService(PaymentService payments, PaymentRepository paymentRows, DriverEarningRepository earnings,
                                  @LoadBalanced RestClient.Builder http) {
        this.payments = payments;
        this.paymentRows = paymentRows;
        this.earnings = earnings;
        this.booking = new ServiceCaller(http, "booking-service");
        this.ride = new ServiceCaller(http, "ride-service");
        this.user = new ServiceCaller(http, "user-service");
    }

    /** Une reservation encore CONFIRMED doit d'abord etre annulee : sinon le passager garderait sa place sans payer. */
    public InternalRefundResponse adminRefund(Long paymentId, String reason, Long adminId) {
        PaymentResponse payment = payments.findById(paymentId);
        BookingInfo info = booking.get(BookingInfo.class, "/internal/bookings/{id}", payment.bookingId());
        if (!Set.of("CANCELLED", "COMPLETED").contains(info.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Reservation " + info.status() + " : elle doit d'abord etre annulee ou terminee.");
        }
        return payments.refund(payment.bookingId(), reason, "admin:" + adminId);
    }

    public Earnings earnings(Long driverId) {
        List<String> unavailable = new ArrayList<>();
        List<DriverEarning> rows = earnings.findByDriverIdOrderByEarnedAtDesc(driverId);
        BigDecimal total = rows.stream().filter(e -> !e.isRefunded()).map(DriverEarning::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        RideStats rideStats = section(unavailable, "ride",
                () -> ride.get(RideStats.class, "/internal/rides/stats?driverId={id}", driverId));
        BookingStats bookingStats = section(unavailable, "booking",
                () -> booking.get(BookingStats.class, "/internal/bookings/driver-stats?driverId={id}", driverId));
        return new Earnings(driverId, total, rows.stream().map(e -> new EarningLine(e.getBookingId(), e.getRideId(),
                e.getAmount(), e.getEarnedAt(), e.isRefunded())).toList(), rideStats, bookingStats, unavailable);
    }

    public Report report(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "to doit suivre from.");
        List<Payment> rows = paymentRows.findByPaymentDateBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay().minusNanos(1000))
                .stream().filter(p -> p.getStatus() != PaymentStatus.PENDING && p.getStatus() != PaymentStatus.FAILED).toList();
        List<Payment> kept = rows.stream().filter(p -> p.getStatus() != PaymentStatus.REFUNDED).toList();
        BigDecimal collected = sum(rows), net = sum(kept);
        List<String> unavailable = new ArrayList<>();

        List<TopPayer> payers = new ArrayList<>();
        for (var entry : top(kept, Payment::getPayerId)) {
            UserInfo info = unavailable.contains("user") ? null : section(unavailable, "user",
                    () -> user.get(UserInfo.class, "/internal/users/{id}", entry.getKey()));
            payers.add(new TopPayer(entry.getKey(), info == null ? null : info.firstName() + " " + info.lastName(), entry.getValue()));
        }
        Map<String, Long> bookingCounts = section(unavailable, "booking",
                () -> booking.get(COUNTS, "/internal/bookings/stats?from={from}&to={to}", from, to));

        var best = top(kept.stream().filter(p -> p.getRideId() != null).toList(), Payment::getRideId);
        String ids = best.stream().map(e -> e.getKey().toString()).collect(Collectors.joining(","));
        List<RideInfo> found = best.isEmpty() ? List.of()
                : section(unavailable, "ride", () -> ride.get(RIDES, "/internal/rides?ids={ids}", ids));
        Map<Long, RideInfo> byId = found == null ? Map.of()
                : found.stream().collect(Collectors.toMap(RideInfo::id, r -> r));
        List<TopRide> topRides = best.stream().map(e -> {
            RideInfo r = byId.get(e.getKey());
            return new TopRide(e.getKey(), r == null ? null : r.departureCity() + " - " + r.destinationCity(), e.getValue());
        }).toList();
        return new Report(from, to, rows.size(), collected, collected.subtract(net), net, payers, topRides, bookingCounts, unavailable);
    }

    private static List<Map.Entry<Long, BigDecimal>> top(List<Payment> rows, java.util.function.Function<Payment, Long> key) {
        return rows.stream().collect(Collectors.groupingBy(key, Collectors.reducing(BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)))
                .entrySet().stream().sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed()).limit(TOP).toList();
    }

    private static BigDecimal sum(List<Payment> rows) {
        return rows.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 404 du partenaire : donnee absente. Panne : la section est citee dans unavailableSections. */
    private static <T> T section(List<String> unavailable, String name, Supplier<T> call) {
        try {
            return call.get();
        } catch (RemoteException ex) {
            if (ex.isUnavailable()) unavailable.add(name);
            return null;
        }
    }
}
