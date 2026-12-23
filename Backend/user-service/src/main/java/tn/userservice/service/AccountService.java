package tn.userservice.service;

import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tn.campusride.common.http.ServiceCaller;
import tn.userservice.dto.WarningResponse;
import tn.userservice.entity.AccountWarning;
import tn.userservice.entity.User;
import tn.userservice.events.UserEvents;
import tn.userservice.exception.ApiException;
import tn.userservice.exception.UserNotFoundException;
import tn.userservice.repository.AccountWarningRepository;
import tn.userservice.repository.UserRepository;

/** Fermeture, desactivation, reactivation et avertissements d'un compte (U-B1, U-A2). */
@Service
public class AccountService {
    static final int MAX_WARNINGS = 3;
    /** Seul l'identifiant est lu dans les reponses de Booking et de Ride. */
    public record Ref(Long id) {}
    private static final ParameterizedTypeReference<List<Ref>> REFS = new ParameterizedTypeReference<>() {};
    private final UserRepository users;
    private final AccountWarningRepository warnings;
    private final UserEvents events;
    private final TransactionTemplate tx;
    private final ServiceCaller booking;
    private final ServiceCaller ride;

    public AccountService(UserRepository users, AccountWarningRepository warnings, UserEvents events,
                          TransactionTemplate tx, @LoadBalanced RestClient.Builder http) {
        this.users = users;
        this.warnings = warnings;
        this.events = events;
        this.tx = tx;
        this.booking = new ServiceCaller(http, "booking-service");
        this.ride = new ServiceCaller(http, "ride-service");
    }

    /** U-B1 : refuse (409) s'il reste une reservation ou un trajet actif ; 503 si on ne peut pas le verifier. */
    public void close(long userId) {
        if (!booking.get(REFS, "/internal/bookings/active?userId={id}", userId).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Fermeture refusée : vous avez une réservation active");
        }
        if (!ride.get(REFS, "/internal/rides/active?driverId={id}", userId).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Fermeture refusée : vous avez un trajet actif");
        }
        tx.executeWithoutResult(status -> change(userId, User.Status.DISABLED));
    }

    @Transactional
    public String setStatus(long userId, User.Status status) {
        return change(userId, status).getStatus().name();
    }

    /** Un signalement ne compte qu'une fois ; au troisieme avertissement le compte est desactive. */
    @Transactional
    public WarningResponse warn(long userId, long reportId, String reason) {
        User user = users.findForUpdate(userId).orElseThrow(() -> new UserNotFoundException(userId));
        var existing = warnings.findById(reportId);
        if (existing.isPresent() && !existing.get().getUserId().equals(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ce signalement concerne un autre utilisateur");
        }
        if (existing.isEmpty()) {
            warnings.saveAndFlush(new AccountWarning(reportId, userId, reason));
            if (warnings.countByUserId(userId) >= MAX_WARNINGS) change(userId, User.Status.DISABLED);
        }
        return new WarningResponse(userId, warnings.countByUserId(userId), user.getStatus().name());
    }

    private User change(long userId, User.Status status) {
        User user = users.findForUpdate(userId).orElseThrow(() -> new UserNotFoundException(userId));
        if (user.changeStatus(status)) events.statusChanged(user);
        return user;
    }
}
