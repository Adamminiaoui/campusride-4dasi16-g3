package tn.campusride.review.reputation;

import java.time.Clock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tn.campusride.review.messaging.OutboxPublisher;

@Component
@Profile("c2 & !demo")
public class ReputationPublisher extends OutboxPublisher {
    public ReputationPublisher(JdbcTemplate db, RabbitTemplate rabbit,
            @Value("${review.c2.exchange}") String exchange, @Value("${review.c2.out-key}") String key) {
        super(Stream.REPUTATION, db, rabbit, Clock.systemUTC(), exchange, key);
    }
}
