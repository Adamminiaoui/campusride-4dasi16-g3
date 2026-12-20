package tn.campusride.review.invitation;

import org.springframework.scheduling.annotation.Scheduled;

public record InvitationJobs(InvitationPublisher publisher, InvitationStore store) {
    @Scheduled(fixedDelayString = "${review.c1.poll-ms:2000}", initialDelayString = "${review.c1.start-ms:2000}")
    public void dispatch() {
        for (int i = 0; i < 25; i++) {
            if (!publisher.publishOne()) break;
        }
    }

    @Scheduled(fixedDelay = 60000, initialDelayString = "${review.c1.start-ms:2000}")
    public void expire() {
        store.reconcile();
    }
}
