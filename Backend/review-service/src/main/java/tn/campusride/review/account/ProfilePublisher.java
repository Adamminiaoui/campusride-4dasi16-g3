package tn.campusride.review.account;

import java.time.Clock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tn.campusride.review.messaging.OutboxPublisher;

@Component
@Profile("c3 & !demo")
public class ProfilePublisher extends OutboxPublisher {
    public ProfilePublisher(JdbcTemplate db, RabbitTemplate rabbit,
            @Value("${review.c3.exchange}") String exchange, @Value("${review.c3.out-key}") String key) {
        super(Stream.PROFILE, db, rabbit, Clock.systemUTC(), exchange, key);
    }
}
