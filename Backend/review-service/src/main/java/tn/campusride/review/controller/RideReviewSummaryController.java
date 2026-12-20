package tn.campusride.review.controller;

import org.springframework.web.bind.annotation.*;
import tn.campusride.review.dto.RideReviewSummary;
import tn.campusride.review.service.RideReviewSummaryService;

@RestController
public class RideReviewSummaryController {
    private final RideReviewSummaryService summaries;

    public RideReviewSummaryController(RideReviewSummaryService summaries) {
        this.summaries = summaries;
    }

    @GetMapping("/api/admin/reviews/rides/{rideId}/summary")
    public RideReviewSummary get(@PathVariable("rideId") long rideId) {
        return summaries.get(rideId);
    }
}
