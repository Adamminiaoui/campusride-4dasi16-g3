package tn.campusride.review.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import tn.campusride.review.reputation.ReputationChange;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.review.repository.ReputationRepository;
import tn.campusride.review.repository.ReviewRepository;
import tn.campusride.review.service.ReputationService;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ReputationStore {
    private final ReputationRepository reputations;
    private final ReviewRepository reviews;
    private final ReputationService calculator;
    private final ApplicationEventPublisher events;

    public ReputationStore(ReputationRepository reputations, ReviewRepository reviews, ReputationService calculator,
                           ApplicationEventPublisher events) {
        this.events = events;
        this.reputations = reputations;
        this.reviews = reviews;
        this.calculator = calculator;
    }

    public void lock(Long userId) {
        reputations.initialize(userId);
        reputations.lock(userId);
    }

    public void refresh(Long userId, ReputationChange.Reason reason) {
        reviews.flush();
        var value = calculator.getReputation(userId);
        var stored = reputations.lock(userId);
        if (stored.getAverageRating().compareTo(value.averageRating()) == 0
                && stored.getReviewCount().equals(value.reviewCount())) return;
        var change = new ReputationChange(userId, stored.getAverageRating(), value.averageRating(),
                stored.getReviewCount(), value.reviewCount(), reason);
        stored.setAverageRating(value.averageRating());
        stored.setReviewCount(value.reviewCount());
        events.publishEvent(change);
    }
}
