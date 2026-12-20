package tn.campusride.review.invitation;

import java.time.Clock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.campusride.review.messaging.OutboxPublisher;

public class InvitationPublisher extends OutboxPublisher {
    public InvitationPublisher(JdbcTemplate db, RabbitTemplate rabbit, Clock clock, String exchange, String key) {
        super(Stream.INVITATION, db, rabbit, clock, exchange, key);
    }
}
