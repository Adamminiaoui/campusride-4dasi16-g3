package tn.campusride.vehicle.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;
import tn.campusride.vehicle.dto.DocumentResponse;
import tn.campusride.vehicle.dto.VehicleResponse;
import tn.campusride.vehicle.entity.*;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.*;

/** V-B1 dossier de verification (User + Review) et V-B2 vue d'ensemble du conducteur (Ride + Review). */
@Service
public class DriverFileService {
    public record VerificationSummary(Long id, Long vehicleId, Long driverId, String plate, VehicleStatus status,
            String adminComment, LocalDateTime requestedAt, LocalDateTime decidedAt) {}
    public record Contact(Long id, String fullName, String email, String status) {}
    public record Reputation(Long userId, BigDecimal averageRating, Integer reviewCount) {}
    public record VerificationFile(VerificationSummary request, VehicleResponse vehicle, List<DocumentResponse> documents,
            Contact driver, Reputation reputation, List<String> unavailableSections) {}
    public record Overview(List<VehicleResponse> vehicles, List<Map<String, Object>> activeRides,
            Reputation reputation, List<String> unavailableSections) {}
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {};

    private final VehicleRepository vehicles;
    private final VerificationRequestRepository requests;
    private final DriverDocumentRepository documents;
    private final DriverReputationRepository copies;
    private final TransactionTemplate tx;
    private final ServiceCaller user;
    private final ServiceCaller review;
    private final ServiceCaller ride;

    public DriverFileService(VehicleRepository vehicles, VerificationRequestRepository requests, DriverDocumentRepository documents,
                             DriverReputationRepository copies, TransactionTemplate tx, @LoadBalanced RestClient.Builder http) {
        this.vehicles = vehicles;
        this.requests = requests;
        this.documents = documents;
        this.copies = copies;
        this.tx = tx;
        this.user = new ServiceCaller(http, "user-service");
        this.review = new ServiceCaller(http, "review-service");
        this.ride = new ServiceCaller(http, "ride-service");
    }

    public List<VerificationSummary> list(VehicleStatus status) {
        return tx.execute(s -> (status == null ? requests.findAllByOrderByRequestedAtDesc()
                : requests.findByStatusOrderByRequestedAtAsc(status)).stream().map(DriverFileService::summary).toList());
    }

    public VerificationFile file(Long id) {
        record Local(VerificationSummary request, VehicleResponse vehicle, List<DocumentResponse> documents) {}
        Local local = tx.execute(s -> {
            VerificationRequest r = requests.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Demande de vérification introuvable : " + id));
            return new Local(summary(r), VehicleResponse.from(r.getVehicle()),
                    documents.findByVehicle_IdOrderByUploadedAtDesc(r.getVehicle().getId()).stream().map(DocumentResponse::from).toList());
        });
        List<String> unavailable = new ArrayList<>();
        Long driverId = local.vehicle().driverId();
        Contact contact = section(unavailable, "user", () -> user.get(Contact.class, "/internal/users/{id}/contact", driverId));
        return new VerificationFile(local.request(), local.vehicle(), local.documents(), contact,
                reputation(driverId, unavailable), unavailable);
    }

    public Overview overview(long driverId) {
        List<String> unavailable = new ArrayList<>();
        var mine = vehicles.findByDriverId(driverId).stream().map(VehicleResponse::from).toList();
        var rides = section(unavailable, "ride", () -> ride.get(LIST, "/internal/rides/active?driverId={id}", driverId));
        return new Overview(mine, rides, reputation(driverId, unavailable), unavailable);
    }

    /** Review en panne : derniere reputation recue par RabbitMQ, avec "review" dans unavailableSections. */
    private Reputation reputation(Long driverId, List<String> unavailable) {
        Reputation live = section(unavailable, "review",
                () -> review.get(Reputation.class, "/internal/reviews/reputation/{id}", driverId));
        return live != null ? live : copies.findById(driverId)
                .map(c -> new Reputation(driverId, c.getAverageRating(), c.getReviewCount())).orElse(null);
    }

    private static <T> T section(List<String> unavailable, String name, Supplier<T> call) {
        try {
            return call.get();
        } catch (RemoteException ex) {
            unavailable.add(name);
            return null;
        }
    }

    private static VerificationSummary summary(VerificationRequest r) {
        return new VerificationSummary(r.getId(), r.getVehicle().getId(), r.getVehicle().getDriverId(), r.getVehicle().getPlate(),
                r.getStatus(), r.getAdminComment(), r.getRequestedAt(), r.getDecidedAt());
    }
}
