package tn.campusride.review.reputation;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@Profile("c2 & !demo")
@EnableScheduling
public class ReputationConfiguration {
    private final ReputationPublisher publisher;

    public ReputationConfiguration(ReputationPublisher publisher) {
        this.publisher = publisher;
    }

    @Bean
    @Profile("!c1")
    TopicExchange reputationExchange(@Value("${review.c2.exchange}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Scheduled(fixedDelayString = "${review.c2.poll-ms:2000}", initialDelayString = "${review.c2.start-ms:2000}")
    public void dispatch() {
        for (int i = 0; i < 25; i++) {
            if (!publisher.publishOne()) break;
        }
    }
}
