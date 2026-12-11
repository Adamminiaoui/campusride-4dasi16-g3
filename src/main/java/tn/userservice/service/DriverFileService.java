package tn.userservice.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.userservice.client.DriverStatusResponse;
import tn.userservice.client.VehicleDriverClient;
import tn.userservice.dto.ContactResponse;
import tn.userservice.dto.DriverFileResponse;
import tn.userservice.dto.InternalUserResponse;
import tn.userservice.exception.ApiException;
import tn.userservice.exception.DownstreamUnavailableException;

import java.util.ArrayList;
import java.util.List;

@Service
public class DriverFileService {

    private final UserService userService;
    private final VehicleDriverClient vehicleDriverClient;

    public DriverFileService(UserService userService, VehicleDriverClient vehicleDriverClient) {
        this.userService = userService;
        this.vehicleDriverClient = vehicleDriverClient;
    }

    public DriverFileResponse getDriverFile(Long id) {
        InternalUserResponse user = userService.getInternalUser(id);   // 404 si inconnu
        ContactResponse contact = userService.getContact(id);

        String verificationStatus = null;
        Integer vehicleCount = null;
        List<String> unavailable = new ArrayList<>();

        try {
            DriverStatusResponse driver = vehicleDriverClient.getDriverStatus(id);
            verificationStatus = driver.verificationStatus();
            vehicleCount = driver.vehicleCount();

            boolean hasDriverRole = user.roles().contains("DRIVER");
            if (!hasDriverRole && "NONE".equals(verificationStatus)) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Cet utilisateur n'est pas conducteur et n'a aucune demande de vérification");
            }
        } catch (DownstreamUnavailableException ex) {
            unavailable.add("vehicleDriver");   // réponse partielle : le profil reste affiché
        }

        return new DriverFileResponse(user.id(), user.firstName(), user.lastName(),
                contact.email(), user.status(), user.roles(), user.universityId(),
                verificationStatus, vehicleCount, unavailable);
    }
}
