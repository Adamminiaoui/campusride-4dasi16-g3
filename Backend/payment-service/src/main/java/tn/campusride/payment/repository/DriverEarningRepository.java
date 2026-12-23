package tn.campusride.payment.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.payment.entity.DriverEarning;

public interface DriverEarningRepository extends JpaRepository<DriverEarning, Long> {
    List<DriverEarning> findByDriverIdOrderByEarnedAtDesc(Long driverId);
    Optional<DriverEarning> findByBookingId(Long bookingId);
}
