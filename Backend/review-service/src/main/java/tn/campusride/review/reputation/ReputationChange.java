package tn.campusride.review.reputation;

import java.math.BigDecimal;

public record ReputationChange(long userId, BigDecimal oldAverage, BigDecimal newAverage,
                               int oldReviewCount, int reviewCount, Reason reason) {
    public enum Reason { REVIEW_CREATED, REVIEW_UPDATED, REVIEW_DELETED, REVIEW_HIDDEN, REVIEW_RESTORED }
}
