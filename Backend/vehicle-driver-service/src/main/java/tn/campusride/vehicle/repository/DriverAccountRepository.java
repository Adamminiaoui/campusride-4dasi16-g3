package tn.campusride.vehicle.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.vehicle.entity.DriverAccount;

public interface DriverAccountRepository extends JpaRepository<DriverAccount, Long> {
}
