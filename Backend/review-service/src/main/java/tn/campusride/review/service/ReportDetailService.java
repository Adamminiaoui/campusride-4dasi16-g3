package tn.campusride.review.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.review.client.UserClient;
import tn.campusride.review.dto.ReportDetail;
import tn.campusride.review.dto.ReportDetail.History;
import tn.campusride.review.entity.ReportStatus;
import tn.campusride.review.repository.ReportRepository;
import tn.campusride.review.repository.ReviewRepository;

@Service
public class ReportDetailService {
    private final ReportRepository reports;
    private final ReviewRepository reviews;
    private final UserClient users;

    public ReportDetailService(ReportRepository reports, ReviewRepository reviews, UserClient users) {
        this.reports = reports;
        this.reviews = reviews;
        this.users = users;
    }

    public ReportDetail get(Long id) {
        if (id == null || id <= 0) throw new IllegalArgumentException("Identifiant invalide");
        var report = reports.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Signalement introuvable"));
        var review = reviews.findById(report.getReviewId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Avis introuvable"));
        var history = reports.findHistory(review.getAuthorId(), report.getCreatedAt(), id).stream()
                .map(r -> new History(r.getId(), r.getReviewId(), r.getReason(), r.getStatus(), r.getCreatedAt()))
                .toList();
        long confirmed = history.stream().filter(h -> h.status() == ReportStatus.ACCEPTED).count();

        // Do not hold a database transaction during remote calls.
        var author = users.find(review.getAuthorId());
        var reporter = review.getAuthorId().equals(report.getReporterId())
                ? author : users.find(report.getReporterId());
        return new ReportDetail(id, report.getReason(), report.getStatus(), report.getCreatedAt(),
                review, author, reporter, history, confirmed, ReportPriority.calculate(report.getReason(), confirmed));
    }
}
