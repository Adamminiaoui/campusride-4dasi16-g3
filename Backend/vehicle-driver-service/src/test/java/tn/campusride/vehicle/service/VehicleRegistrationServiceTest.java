package tn.campusride.vehicle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Constructor;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tn.campusride.vehicle.client.UserProfile;
import tn.campusride.vehicle.client.UserServiceClient;
import tn.campusride.vehicle.entity.Vehicle;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.exception.DuplicatePlateException;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.exception.UniversityRequiredException;
import tn.campusride.vehicle.exception.UserAccountRejectedException;
import tn.campusride.vehicle.exception.UserServiceUnavailableException;
import tn.campusride.vehicle.exception.VehicleLimitExceededException;
import tn.campusride.vehicle.repository.VehicleRepository;

@ExtendWith(MockitoExtension.class)
class VehicleRegistrationServiceTest {

    @Mock VehicleRepository vehicles;
    @Mock UserServiceClient userService;
    @Mock tn.campusride.vehicle.repository.VerificationRequestRepository requests;
    @org.mockito.Spy org.springframework.transaction.support.TransactionTemplate tx =
            new org.springframework.transaction.support.TransactionTemplate(
                    org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class));
    @InjectMocks VehicleRegistrationService service;

    // Vehicle a un constructeur protégé : on le crée par réflexion
    private Vehicle newVehicle(Long driverId, String plate, VehicleStatus status) throws Exception {
        Constructor<Vehicle> c = Vehicle.class.getDeclaredConstructor();
        c.setAccessible(true);
        Vehicle v = c.newInstance();
        v.setDriverId(driverId);
        v.setPlate(plate);
        v.setBrand("Toyota");
        v.setModel("Corolla");
        v.setSeats(4);
        v.setColor("Gris");
        v.setStatus(status);
        return v;
    }

    private UserProfile user(String status, Long universityId) {
        return new UserProfile(1L, "Amine", "Ben Ali", status, List.of("PASSENGER"), universityId);
    }

    @Test
    void creationAcceptee_statutForceAPending() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-1")).thenReturn(false);
        when(userService.getUser(1L)).thenReturn(user("ACTIVE", 2L));
        when(vehicles.countByDriverId(1L)).thenReturn(0L);
        when(vehicles.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));

        Vehicle saved = service.register(newVehicle(1L, "TN-1", VehicleStatus.VERIFIED));

        assertEquals(VehicleStatus.PENDING, saved.getStatus());   // VERIFIED envoyé, PENDING enregistré
    }

    @Test
    void troisiemeVehicule_estAccepte() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-2")).thenReturn(false);
        when(userService.getUser(1L)).thenReturn(user("ACTIVE", 2L));
        when(vehicles.countByDriverId(1L)).thenReturn(2L);
        when(vehicles.save(any(Vehicle.class))).thenAnswer(i -> i.getArgument(0));

        Vehicle saved = service.register(newVehicle(1L, "TN-2", VehicleStatus.PENDING));

        assertEquals(VehicleStatus.PENDING, saved.getStatus());
    }

    @Test
    void quatriemeVehicule_estRefuse() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-3")).thenReturn(false);
        when(userService.getUser(1L)).thenReturn(user("ACTIVE", 2L));
        when(vehicles.countByDriverId(1L)).thenReturn(3L);

        assertThrows(VehicleLimitExceededException.class,
                () -> service.register(newVehicle(1L, "TN-3", VehicleStatus.PENDING)));
        verify(vehicles, never()).save(any());
    }

    @Test
    void plaqueDejaUtilisee_neContactePasUser() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-4")).thenReturn(true);

        assertThrows(DuplicatePlateException.class,
                () -> service.register(newVehicle(1L, "TN-4", VehicleStatus.PENDING)));
        verify(userService, never()).getUser(any());
        verify(vehicles, never()).save(any());
    }

    @Test
    void utilisateurInconnu_rienEnregistre() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-5")).thenReturn(false);
        when(userService.getUser(999999L))
                .thenThrow(new ResourceNotFoundException("Utilisateur introuvable : 999999"));

        assertThrows(ResourceNotFoundException.class,
                () -> service.register(newVehicle(999999L, "TN-5", VehicleStatus.PENDING)));
        verify(vehicles, never()).save(any());
    }

    @Test
    void compteDesactive_estRefuse() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-6")).thenReturn(false);
        when(userService.getUser(1L)).thenReturn(user("DISABLED", 2L));

        assertThrows(UserAccountRejectedException.class,
                () -> service.register(newVehicle(1L, "TN-6", VehicleStatus.PENDING)));
        verify(vehicles, never()).save(any());
    }

    @Test
    void universiteAbsente_estRefuse() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-7")).thenReturn(false);
        when(userService.getUser(1L)).thenReturn(user("ACTIVE", null));

        assertThrows(UniversityRequiredException.class,
                () -> service.register(newVehicle(1L, "TN-7", VehicleStatus.PENDING)));
        verify(vehicles, never()).save(any());
    }

    @Test
    void userEnPanne_rienEnregistre() throws Exception {
        when(vehicles.existsByPlateIgnoreCase("TN-8")).thenReturn(false);
        when(userService.getUser(1L))
                .thenThrow(new UserServiceUnavailableException("User Service injoignable"));

        assertThrows(UserServiceUnavailableException.class,
                () -> service.register(newVehicle(1L, "TN-8", VehicleStatus.PENDING)));
        verify(vehicles, never()).save(any());
    }
}