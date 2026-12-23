
package tn.campusride.review.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.review.entity.Report;
import tn.campusride.review.entity.ReportStatus;

import java.util.List;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportRepository extends JpaRepository<Report, Long> {
    void deleteByReviewId(Long reviewId);

    List<Report> findByStatus(ReportStatus status);

    interface ReportCounts {
        long getConfirmed();
        long getDistinctReviews();
    }

    @Query("""
            select count(r) as confirmed, count(distinct r.reviewId) as distinctReviews
            from Report r join r.review v
            where v.authorId = :author and r.status = :status
            """)
    ReportCounts countReportedReviews(@Param("author") Long author, @Param("status") ReportStatus status);

    @Query("""
            select r from Report r join r.review v
            where v.authorId = :author
              and (r.createdAt < :created or (r.createdAt = :created and r.id < :id))
            order by r.createdAt desc, r.id desc
            """)
    List<Report> findHistory(@Param("author") Long author, @Param("created") LocalDateTime created,
                             @Param("id") Long id);

    boolean existsByReviewIdAndReporterId(
            Long reviewId,
            Long reporterId
    );
}
