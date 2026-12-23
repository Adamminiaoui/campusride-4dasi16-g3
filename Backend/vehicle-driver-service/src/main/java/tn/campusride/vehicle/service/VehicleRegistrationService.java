package tn.campusride.vehicle.service;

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

    public VehicleRegistrationService(VehicleRepository vehicles, UserServiceClient userService) {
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
        return vehicles.save(vehicle);
    }
}
