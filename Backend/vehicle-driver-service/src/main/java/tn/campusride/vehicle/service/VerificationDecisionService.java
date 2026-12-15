package tn.campusride.vehicle.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tn.campusride.vehicle.client.UserServiceClient;
import tn.campusride.vehicle.dto.VerificationDecisionResponse;
import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.entity.VerificationRequest;
import tn.campusride.vehicle.exception.InvalidVerificationStatusException;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.VerificationRequestRepository;

import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class VerificationDecisionService {
    private final VerificationRequestRepository requests;
    private final UserServiceClient userService;

    public VerificationDecisionService(VerificationRequestRepository requests, UserServiceClient userService) {
        this.requests = requests;
        this.userService = userService;
    }

    @Transactional
    public VerificationDecisionResponse decide(Long id, String rawStatus, String adminComment) {
        VehicleStatus decision = parseDecision(rawStatus);

        VerificationRequest request = requests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de vérification introuvable : " + id));
        Vehicle vehicle = request.getVehicle();

        // Rôle attribué AVANT la mise à jour : si le User Service échoue,
        // la transaction est annulée et la demande reste inchangée.
        if (decision == VehicleStatus.VERIFIED) {
            userService.assignDriverRole(vehicle.getDriverId());
        }

        request.setStatus(decision);
        request.setAdminComment(adminComment);
        request.setDecidedAt(LocalDateTime.now());
        vehicle.setStatus(decision);

        return VerificationDecisionResponse.from(requests.save(request));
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