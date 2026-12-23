package tn.campusride.ride.repository;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.ride.entity.RidePreference;

@Profile("crud")
public interface RidePreferenceRepository extends JpaRepository<RidePreference, Long> {
    Optional<RidePreference> findByRideId(Long rideId);
}
