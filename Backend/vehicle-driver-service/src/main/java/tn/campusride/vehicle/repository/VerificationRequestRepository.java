package tn.campusride.vehicle.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.entity.VerificationRequest;

import java.util.List;

public interface VerificationRequestRepository extends JpaRepository<VerificationRequest, Long> {
    List<VerificationRequest> findByStatusOrderByRequestedAtAsc(VehicleStatus status);
    List<VerificationRequest> findByVehicle_IdOrderByRequestedAtDesc(Long vehicleId);

    List<VerificationRequest> findAllByOrderByRequestedAtDesc();
}
