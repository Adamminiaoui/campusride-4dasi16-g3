package tn.userservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.userservice.entity.AccountWarning;

public interface AccountWarningRepository extends JpaRepository<AccountWarning, Long> {
    int countByUserId(Long userId);
}
