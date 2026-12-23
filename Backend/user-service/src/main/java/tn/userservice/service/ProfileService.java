package tn.userservice.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;
import tn.userservice.client.PaymentClient;
import tn.userservice.client.PaymentSummaryResponse;
import tn.userservice.dto.*;
import tn.userservice.exception.DownstreamUnavailableException;
import tn.userservice.entity.PendingReview;
import tn.userservice.repository.PendingReviewRepository;
import tn.userservice.repository.UserReputationRepository;

/** U-S1 profil de confiance (Review) et U-B2 tableau de bord (Booking + Payment + Review), avec reponses partielles. */
@Service
public class ProfileService {
    private record Reputation(Long userId, BigDecimal averageRating, Integer reviewCount) {}
    private static final ParameterizedTypeReference<List<Map<String, Object>>> BOOKINGS = new ParameterizedTypeReference<>() {};
    record OpenInvitation(String invitationId) {}
    private static final org.springframework.core.ParameterizedTypeReference<List<OpenInvitation>> INVITATIONS =
            new org.springframework.core.ParameterizedTypeReference<>() {};
    private final UserService users;
    private final UserReputationRepository copies;
    private final PendingReviewRepository pending;
    private final PaymentClient payments;
    private final ServiceCaller review;
    private final ServiceCaller booking;

    public ProfileService(UserService users, UserReputationRepository copies, PendingReviewRepository pending,
                          PaymentClient payments, @LoadBalanced RestClient.Builder http) {
        this.users = users;
        this.copies = copies;
        this.pending = pending;
        this.payments = payments;
        this.review = new ServiceCaller(http, "review-service");
        this.booking = new ServiceCaller(http, "booking-service");
    }

    public TrustProfileResponse trust(Long id) {
        InternalUserResponse user = users.getInternalUser(id);   // 404 si inconnu
        List<String> unavailable = new ArrayList<>();
        BigDecimal average = BigDecimal.ZERO;
        int count = 0;
        try {
            Reputation live = review.get(Reputation.class, "/internal/reviews/reputation/{id}", id);
            average = live.averageRating() == null ? BigDecimal.ZERO : live.averageRating();
            count = live.reviewCount() == null ? 0 : live.reviewCount();
        } catch (RemoteException ex) {
            // Review en panne : derniere reputation recue par RabbitMQ (U-A3), signalee comme telle.
            unavailable.add("review");
            var copy = copies.findById(id);
            if (copy.isPresent()) {
                average = copy.get().getAverageRating();
                count = copy.get().getReviewCount();
            }
        }
        return new TrustProfileResponse(id, user.firstName(), user.status(), average, count, level(average, count), unavailable);
    }

    /** NEW : moins de 3 avis ; TOP : 4,7 et 10 avis ; TRUSTED : 4,0 ; sinon STANDARD. */
    public static String level(BigDecimal average, int count) {
        if (count < 3) return "NEW";
        if (count >= 10 && average.compareTo(new BigDecimal("4.7")) >= 0) return "TOP";
        return average.compareTo(new BigDecimal("4.0")) >= 0 ? "TRUSTED" : "STANDARD";
    }

    public DashboardResponse dashboard(Long id) {
        List<String> unavailable = new ArrayList<>();
        TrustProfileResponse trust = trust(id);
        unavailable.addAll(trust.unavailableSections());
        var bookings = section(unavailable, "booking",
                () -> booking.get(BOOKINGS, "/internal/bookings?userId={id}", id));
        PaymentSummaryResponse payment = section(unavailable, "payment", () -> payments.getSummary(id));
        var toReview = openInvitations(id).stream()
                .map(p -> new DashboardResponse.PendingReviewItem(p.getRideId(), p.getTargetUserId(), p.getExpiresAt())).toList();
        return new DashboardResponse(id, trust.firstName(), trust.averageRating(), trust.reviewCount(), trust.trustLevel(),
                bookings, payment, toReview, unavailable);
    }

    /** Review sait quelles invitations sont encore ouvertes (avis donne, compte desactive). S'il est en panne : copie locale. */
    private List<PendingReview> openInvitations(Long id) {
        List<PendingReview> local = pending.findByAuthorIdAndExpiresAtAfterOrderByExpiresAt(id, Instant.now());
        if (local.isEmpty()) return local;
        try {
            var open = review.get(INVITATIONS, "/internal/reviews/invitations?authorId={id}", id).stream()
                    .map(OpenInvitation::invitationId).toList();
            return local.stream().filter(p -> open.contains(p.getInvitationId())).toList();
        } catch (RemoteException ex) {
            return local;
        }
    }

    private static <T> T section(List<String> unavailable, String name, Supplier<T> call) {
        try {
            return call.get();
        } catch (RemoteException | DownstreamUnavailableException ex) {
            unavailable.add(name);
            return null;
        }
    }
}
