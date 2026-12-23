package tn.campusride.review.controller;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.review.dto.ReputationResponse;
import tn.campusride.review.service.ReputationService;

/** Reputation pour Ride, User et Recommendation. En-tete X-Internal-Key obligatoire, jamais route par la Gateway. */
@RestController
@RequestMapping("/internal/reviews/reputation")
public class InternalReputationController {
    private static final int MAX_IDS = 100;
    private final ReputationService reputations;

    public InternalReputationController(ReputationService reputations) { this.reputations = reputations; }

    @GetMapping("/{userId}")
    public ReputationResponse one(@PathVariable("userId") Long userId) { return reputations.getReputation(userId); }

    @GetMapping
    public List<ReputationResponse> many(@RequestParam("ids") List<Long> ids) {
        if (ids.isEmpty() || ids.size() > MAX_IDS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Entre 1 et " + MAX_IDS + " identifiants");
        }
        return ids.stream().distinct().map(reputations::getReputation).toList();
    }
}
