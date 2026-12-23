package tn.userservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.userservice.entity.User;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

    java.util.List<User> findByUniversityId(Long universityId);

    java.util.List<User> findByIdentityPendingTrue();

    java.util.List<User> findByEmailAndIdentityPendingTrue(String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = :id")
    Optional<User> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
}
