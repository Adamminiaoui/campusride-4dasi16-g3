package tn.userservice.repository;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.userservice.entity.PendingReview;

public interface PendingReviewRepository extends JpaRepository<PendingReview, String> {
    List<PendingReview> findByAuthorIdAndExpiresAtAfterOrderByExpiresAt(Long authorId, Instant now);
}
