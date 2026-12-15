package tn.campusride.vehicle.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.vehicle.entity.Vehicle;

import java.util.List;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    boolean existsByPlateIgnoreCase(String plate);
    boolean existsByPlateIgnoreCaseAndIdNot(String plate, Long id);
    long countByDriverId(Long driverId);
    List<Vehicle> findByDriverId(Long driverId);
}

