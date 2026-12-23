package tn.campusride.review.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Service;
import tn.campusride.review.client.DriverReliabilityClient;
import tn.campusride.review.client.DriverReliabilityClient.*;
import tn.campusride.review.dto.DriverReliability;
import tn.campusride.review.dto.DriverReliability.*;
import tn.campusride.review.entity.ReportStatus;
import tn.campusride.review.repository.ReportRepository;
import static tn.campusride.review.dto.DriverReliability.Reason.*;
import static tn.campusride.review.dto.DriverReliability.Status.*;

@Service
public class DriverReliabilityService {
    private final DriverReliabilityClient partners;
    private final ReputationService reputation;
    private final ReportRepository reports;

    public DriverReliabilityService(DriverReliabilityClient partners, ReputationService reputation,
                                    ReportRepository reports) {
        this.partners = partners;
        this.reputation = reputation;
        this.reports = reports;
    }

    public DriverReliability evaluate(long id) {
        if (id <= 0) throw new IllegalArgumentException("Conducteur invalide");
        String account = null;
        Boolean driverRole = null;
        String verification = null;
        Bookings bookings = null;
        Feedback feedback = null;
        try {
            User user = partners.user(id);
            if (!Long.valueOf(id).equals(user.id())
                    || !("ACTIVE".equals(user.status()) || "DISABLED".equals(user.status()))) {
                throw new DataUnavailable(USER_UNAVAILABLE);
            }
            account = user.status();
            if (user.roles() != null && user.roles().stream().allMatch(role ->
                    role != null && Set.of("DRIVER", "PASSENGER", "ADMIN").contains(role))) {
                driverRole = user.roles().contains("DRIVER");
            }
            if ("DISABLED".equals(account) || Boolean.FALSE.equals(driverRole)) {
                return new DriverReliability(id, NON_ELIGIBLE, null,
                        "DISABLED".equals(account) ? ACCOUNT_DISABLED : DRIVER_ROLE_REQUIRED,
                        account, driverRole, null, null, null);
            }
            if (driverRole == null) throw new DataUnavailable(USER_UNAVAILABLE);

            Driver driver = partners.driver(id);
            if (!Long.valueOf(id).equals(driver.userId()) || driver.verificationStatus() == null
                    || !Set.of("VERIFIED", "PENDING", "REJECTED", "NONE").contains(driver.verificationStatus())
                    || driver.vehicleCount() == null || driver.vehicleCount() < 0
                    || (driver.vehicleCount() == 0 && !"NONE".equals(driver.verificationStatus()))) {
                throw new DataUnavailable(VEHICLE_UNAVAILABLE);
            }
            verification = driver.verificationStatus();
            if (!"VERIFIED".equals(verification)) {
                return new DriverReliability(id, NON_ELIGIBLE, null, DRIVER_NOT_VERIFIED,
                        account, driverRole, verification, null, null);
            }

            var rep = reputation.getReputation(id);
            var counts = reports.countReportedReviews(id, ReportStatus.ACCEPTED);
            feedback = new Feedback(rep.reviewCount(), rep.reviewCount() == 0 ? null : rep.averageRating(),
                    counts.getConfirmed(), counts.getDistinctReviews());
            bookings = aggregate(id, partners.bookings(id));
            if (bookings.completed() == 0) throw new DataUnavailable(NO_COMPLETED_BOOKINGS);
            if (feedback.reviewCount() == 0) throw new DataUnavailable(NO_VISIBLE_REVIEWS);

            int score = score(bookings, feedback);
            return new DriverReliability(id, score >= 70 ? FIABLE : A_SURVEILLER, score, SCORED,
                    account, driverRole, verification, bookings, feedback);
        } catch (DataUnavailable ex) {
            return new DriverReliability(id, INCOMPLET, null, ex.reason(),
                    account, driverRole, verification, bookings, feedback);
        }
    }

    static Bookings aggregate(long driverId, Booking[] rows) {
        var ids = new HashSet<Long>();
        int completed = 0;
        int cancelled = 0;
        for (var row : rows) {
            if (row == null || row.driverId() == null || row.driverId() <= 0) throw new DataUnavailable(INVALID_BOOKINGS);
            if (row.driverId() != driverId) continue;
            if (row.id() == null || row.id() <= 0 || !ids.add(row.id()) || row.status() == null) {
                throw new DataUnavailable(INVALID_BOOKINGS);
            }
            switch (row.status()) {
                case "COMPLETED" -> completed++;
                case "CANCELLED" -> cancelled++;
                case "PENDING", "CONFIRMED" -> { }
                default -> throw new DataUnavailable(INVALID_BOOKINGS);
            }
        }
        return new Bookings(completed, cancelled);
    }

    static int score(Bookings bookings, Feedback feedback) {
        // A cancellation has no attribution in BookingResponse. Limit its weight to 10 points.
        long finished = (long) bookings.completed() + bookings.cancelled();
        long penalty = 10 * Math.min(3L, feedback.distinctReportedReviews());
        BigDecimal ratingPoints = feedback.averageRating().multiply(BigDecimal.valueOf(18));
        BigDecimal total = ratingPoints.subtract(BigDecimal.valueOf(penalty))
                .multiply(BigDecimal.valueOf(finished)).add(BigDecimal.valueOf(10L * bookings.completed()));
        return Math.max(0, total.divide(BigDecimal.valueOf(finished), 0, RoundingMode.HALF_UP).intValueExact());
    }
}
