package tn.userservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.userservice.entity.UserReputation;

public interface UserReputationRepository extends JpaRepository<UserReputation, Long> {
}
