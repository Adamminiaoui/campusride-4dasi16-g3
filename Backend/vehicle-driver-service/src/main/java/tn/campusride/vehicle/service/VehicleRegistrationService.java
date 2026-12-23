package tn.campusride.vehicle.service;

import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.vehicle.entity.VerificationRequest;
import tn.campusride.vehicle.repository.VerificationRequestRepository;
import org.springframework.stereotype.Service;

import tn.campusride.vehicle.client.UserProfile;
import tn.campusride.vehicle.client.UserServiceClient;
import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.exception.DuplicatePlateException;
import tn.campusride.vehicle.exception.UserAccountRejectedException;
import tn.campusride.vehicle.exception.UniversityRequiredException;
import tn.campusride.vehicle.exception.VehicleLimitExceededException;
import tn.campusride.vehicle.repository.VehicleRepository;

@Service
public class VehicleRegistrationService {
    private static final long MAX_VEHICLES_PER_DRIVER = 3;

    private final VehicleRepository vehicles;
    private final UserServiceClient userService;
    private final VerificationRequestRepository requests;
    private final TransactionTemplate tx;

    public VehicleRegistrationService(VehicleRepository vehicles, UserServiceClient userService,
                                      VerificationRequestRepository requests, TransactionTemplate tx) {
        this.requests = requests;
        this.tx = tx;
        this.vehicles = vehicles;
        this.userService = userService;
    }

    public Vehicle register(Vehicle vehicle) {
        if (vehicles.existsByPlateIgnoreCase(vehicle.getPlate())) {
            throw new DuplicatePlateException(vehicle.getPlate());
        }

        UserProfile user = userService.getUser(vehicle.getDriverId());
        if (user == null || user.id() == null) {
            throw new UserAccountRejectedException("User Service a renvoyé un profil utilisateur invalide");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.status())) {
            throw new UserAccountRejectedException("Le compte utilisateur doit être ACTIVE pour enregistrer un véhicule");
        }
        if (user.universityId() == null) {
            throw new UniversityRequiredException();
        }
        if (vehicles.countByDriverId(user.id()) >= MAX_VEHICLES_PER_DRIVER) {
            throw new VehicleLimitExceededException();
        }

        // Le statut est contrôlé par le serveur : une création commence toujours en attente.
        vehicle.setDriverId(user.id());
        vehicle.setStatus(VehicleStatus.PENDING);
        // Le vehicule et sa demande de verification sont crees ensemble, apres l'appel a User.
        return tx.execute(status -> {
            Vehicle saved = vehicles.save(vehicle);
            requests.save(new VerificationRequest(saved));
            return saved;
        });
    }
}
