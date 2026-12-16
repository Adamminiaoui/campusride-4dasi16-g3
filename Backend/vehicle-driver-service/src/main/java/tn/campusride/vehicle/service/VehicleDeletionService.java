package tn.campusride.vehicle.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tn.campusride.vehicle.client.RideServiceClient;
import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VerificationRequest;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.exception.VehicleInUseException;
import tn.campusride.vehicle.repository.VehicleRepository;
import tn.campusride.vehicle.repository.VerificationRequestRepository;

import java.util.List;

@Service
public class VehicleDeletionService {
    private final VehicleRepository vehicles;
    private final VerificationRequestRepository verificationRequests;
    private final RideServiceClient rideService;

    public VehicleDeletionService(VehicleRepository vehicles,
                                  VerificationRequestRepository verificationRequests,
                                  RideServiceClient rideService) {
        this.vehicles = vehicles;
        this.verificationRequests = verificationRequests;
        this.rideService = rideService;
    }

    @Transactional
    public void delete(Long id) {
        // 1. 404 si le véhicule n'existe pas (Ride n'est pas appelé)
        Vehicle vehicle = vehicles.findById(id).orElseThrow(() -> new ResourceNotFoundException(id));

        // 2. 503 si Ride est indisponible (exception levée, rien n'est supprimé)
        // 3. 409 si le véhicule est utilisé dans un trajet actif
        if (rideService.hasActiveRide(id)) {
            throw new VehicleInUseException(id);
        }

        // 4. Suppression : d'abord les demandes de vérification liées (clé étrangère), puis le véhicule
        List<VerificationRequest> related = verificationRequests.findByVehicle_IdOrderByRequestedAtDesc(id);
        verificationRequests.deleteAll(related);
        vehicles.delete(vehicle);
    }
}