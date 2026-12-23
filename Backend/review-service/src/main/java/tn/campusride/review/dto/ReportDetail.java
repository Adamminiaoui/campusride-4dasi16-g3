package tn.campusride.review.dto;

import java.time.LocalDateTime;
import java.util.List;
import tn.campusride.review.entity.ReportStatus;
import tn.campusride.review.entity.Review;
import tn.campusride.review.service.ReportPriority;

public record ReportDetail(Long id, String reason, ReportStatus status, LocalDateTime createdAt,
                           Review review, Account author, Account reporter, List<History> history,
                           long confirmedCount, ReportPriority priority) {

    public record Account(Long id, String firstName, String lastName, String status, boolean found) {
        public static Account missing(Long id) {
            return new Account(id, null, null, null, false);
        }
    }

    public record History(Long id, Long reviewId, String reason, ReportStatus status, LocalDateTime createdAt) {}
}
