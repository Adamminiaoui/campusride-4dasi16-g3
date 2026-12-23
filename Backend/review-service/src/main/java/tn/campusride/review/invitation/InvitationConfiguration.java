package tn.campusride.review.invitation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.lang.Nullable;
import tn.campusride.review.account.AccountRegistry;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import tn.campusride.review.client.BookingClient;
import tn.campusride.review.repository.ReviewRepository;

@Configuration
@Profile("c1 & !demo")
@EnableScheduling
public class InvitationConfiguration {
    static final String QUEUE = "review.booking.completed.v1";
    static final String DEAD = QUEUE + ".dlq";

    @Bean
    Declarables invitationTopology(@Value("${review.c1.exchange}") String exchange,
                                   @Value("${review.c1.in-key}") String key) {
        var topic = new TopicExchange(exchange, true, false);
        var dead = new DirectExchange(QUEUE + ".dlx", true, false);
        var errors = new Queue(DEAD, true);
        var input = QueueBuilder.durable(QUEUE).deadLetterExchange(dead.getName())
                .deadLetterRoutingKey(DEAD).build();
        return new Declarables(topic, dead, input, errors,
                BindingBuilder.bind(input).to(topic).with(key),
                BindingBuilder.bind(errors).to(dead).with(DEAD));
    }

    @Bean Clock invitationClock() { return Clock.systemUTC(); }

    @Bean InvitationStore invitationStore(JdbcTemplate db, ReviewRepository reviews, ObjectMapper json, Clock clock,
            @Nullable AccountRegistry accounts) {
        return new InvitationStore(db, reviews, json, clock, accounts);
    }

    @Bean InvitationConsumer invitationConsumer(ObjectMapper json, Clock clock, BookingClient booking, InvitationStore store) {
        return new InvitationConsumer(json, clock, booking, store);
    }

    @Bean InvitationPublisher invitationPublisher(JdbcTemplate db, RabbitTemplate rabbit, Clock clock,
            @Value("${review.c1.exchange}") String exchange, @Value("${review.c1.out-key}") String key) {
        return new InvitationPublisher(db, rabbit, clock, exchange, key);
    }

    @Bean InvitationJobs invitationJobs(InvitationPublisher publisher, InvitationStore store) {
        return new InvitationJobs(publisher, store);
    }
}
