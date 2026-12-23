package tn.campusride.vehicle.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.common.security.CurrentUser;
import tn.campusride.vehicle.client.RideServiceClient;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.exception.VehicleInUseException;
import tn.campusride.vehicle.repository.DriverDocumentRepository;
import tn.campusride.vehicle.repository.VehicleRepository;
import tn.campusride.vehicle.repository.VerificationRequestRepository;

/** V-S2 : suppression par le proprietaire, refusee si le vehicule est utilise dans un trajet actif. */
@Service
public class VehicleDeletionService {
    private final VehicleRepository vehicles;
    private final VerificationRequestRepository requests;
    private final DriverDocumentRepository documents;
    private final RideServiceClient rideService;
    private final TransactionTemplate tx;

    public VehicleDeletionService(VehicleRepository vehicles, VerificationRequestRepository requests,
                                  DriverDocumentRepository documents, RideServiceClient rideService, TransactionTemplate tx) {
        this.vehicles = vehicles;
        this.requests = requests;
        this.documents = documents;
        this.rideService = rideService;
        this.tx = tx;
    }

    public void delete(Long id) {
        CurrentUser.requireSelfOrAdmin(vehicles.findById(id).orElseThrow(() -> new ResourceNotFoundException(id)).getDriverId());
        // 503 si Ride est indisponible : rien n'est supprime.
        if (rideService.hasActiveRide(id)) throw new VehicleInUseException(id);
        tx.executeWithoutResult(status -> {
            requests.deleteAll(requests.findByVehicle_IdOrderByRequestedAtDesc(id));
            documents.deleteAll(documents.findByVehicle_IdOrderByUploadedAtDesc(id));
            vehicles.deleteById(id);
        });
    }
}
