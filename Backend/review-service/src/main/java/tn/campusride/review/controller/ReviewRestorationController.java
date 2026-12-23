package tn.campusride.review.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.campusride.review.service.ReviewService;

@RestController
@Profile("c2 & !demo")
public class ReviewRestorationController {
    private final ReviewService reviews;

    public ReviewRestorationController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PutMapping("/api/admin/reviews/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restore(@PathVariable("id") Long id) {
        reviews.restoreReview(id);
    }
}
