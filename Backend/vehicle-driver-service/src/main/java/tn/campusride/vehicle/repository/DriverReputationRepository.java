package tn.campusride.vehicle.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.vehicle.entity.DriverReputation;

public interface DriverReputationRepository extends JpaRepository<DriverReputation, Long> {
}
