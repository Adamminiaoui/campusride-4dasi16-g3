package tn.campusride.ride.stub;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.campusride.ride.client.VehicleValidity;

/**
 * FAUX Vehicle & Driver, pour tester R-S1 tant que le Membre 2 n'a pas pousse /internal/vehicles/{id}/validity.
 * Actif seulement avec le profil stub-vehicle, qui redirige le nom vehicle-driver-service vers ce service-ci
 * (application-stub-vehicle.properties). A NE JAMAIS ACTIVER pendant l'integration d'equipe.
 *
 * Vehicules simules :
 *   4  -> conducteur 11, VERIFIED, 4 places
 *   5  -> conducteur 11, PENDING (pas encore verifie)
 *   6  -> conducteur 12, VERIFIED, 3 places
 *   99 -> repond apres 5 s (pour tester le timeout -> 503)
 *   autre -> 404
 */
@Profile("stub-vehicle")
@RestController
public class StubVehicleController {
    private record FakeVehicle(long driverId, boolean verified, int seats) {}

    private static final Map<Long, FakeVehicle> VEHICLES = Map.of(
            4L, new FakeVehicle(11, true, 4),
            5L, new FakeVehicle(11, false, 4),
            6L, new FakeVehicle(12, true, 3));

    @GetMapping("/internal/vehicles/{id}/validity")
    public ResponseEntity<VehicleValidity> validity(@PathVariable("id") Long id, @RequestParam("driverId") Long driverId)
            throws InterruptedException {
        if (id == 99L) Thread.sleep(5_000);
        FakeVehicle vehicle = VEHICLES.get(id);
        if (vehicle == null) return ResponseEntity.notFound().build();
        boolean valid = vehicle.verified() && vehicle.driverId() == driverId;
        return ResponseEntity.ok(new VehicleValidity(valid, vehicle.seats(), "Stub", "Stub", "Gris"));
    }
}
