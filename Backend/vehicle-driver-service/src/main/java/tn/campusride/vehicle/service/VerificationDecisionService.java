package tn.campusride.vehicle.service;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.common.events.EventPublisher;
import tn.campusride.common.security.CurrentUser;
import tn.campusride.vehicle.client.UserServiceClient;
import tn.campusride.vehicle.dto.VerificationDecisionResponse;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.entity.VerificationRequest;
import tn.campusride.vehicle.exception.InvalidVerificationStatusException;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.VerificationRequestRepository;

/** Decision de l'administrateur ; publie VehicleVerified ou VehicleRejected (V-A1). */
@Service
public class VerificationDecisionService {
    private final VerificationRequestRepository requests;
    private final UserServiceClient userService;
    private final EventPublisher events;
    private final TransactionTemplate tx;

    public VerificationDecisionService(VerificationRequestRepository requests, UserServiceClient userService,
                                       EventPublisher events, TransactionTemplate tx) {
        this.requests = requests;
        this.userService = userService;
        this.events = events;
        this.tx = tx;
    }

    public VerificationDecisionResponse decide(Long id, String rawStatus, String adminComment) {
        VehicleStatus decision = parseDecision(rawStatus);
        long adminId = CurrentUser.id();
        Long driverId = tx.execute(status -> find(id).getVehicle().getDriverId());
        // Role attribue AVANT la mise a jour et hors transaction : si User echoue, la demande reste inchangee.
        // L'appel est rejouable, donc un echec juste apres se corrige en recommencant.
        if (decision == VehicleStatus.VERIFIED) userService.assignDriverRole(driverId);
        return tx.execute(status -> {
            VerificationRequest request = find(id);
            request.setStatus(decision);
            request.setAdminComment(adminComment);
            request.setDecidedBy(adminId);
            request.setDecidedAt(LocalDateTime.now());
            request.getVehicle().setStatus(decision);
            boolean verified = decision == VehicleStatus.VERIFIED;
            events.publish(verified ? "VehicleVerified" : "VehicleRejected",
                    verified ? "vehicle.verified.v1" : "vehicle.rejected.v1",
                    Map.of("vehicleId", request.getVehicle().getId(), "driverId", driverId,
                            "requestId", id, "status", decision.name()));
            return VerificationDecisionResponse.from(request);
        });
    }

    private VerificationRequest find(Long id) {
        return requests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de vérification introuvable : " + id));
    }

    private VehicleStatus parseDecision(String rawStatus) {
        String value = rawStatus == null ? "" : rawStatus.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "VERIFIED" -> VehicleStatus.VERIFIED;
            case "REJECTED" -> VehicleStatus.REJECTED;
            default -> throw new InvalidVerificationStatusException(rawStatus);
        };
    }
}
