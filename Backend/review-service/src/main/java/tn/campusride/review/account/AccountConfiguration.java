package tn.campusride.review.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@Profile("c3 & !demo")
@EnableScheduling
public class AccountConfiguration {
    static final String QUEUE = "review.user.status.v1";
    static final String DEAD = QUEUE + ".dlq";
    private final AccountRegistry registry;
    private final ObjectMapper mapper;
    private final ProfilePublisher publisher;

    public AccountConfiguration(AccountRegistry registry, ObjectMapper mapper, ProfilePublisher publisher) {
        this.registry = registry;
        this.mapper = mapper;
        this.publisher = publisher;
    }

    @Bean
    Declarables accountTopology(@Value("${review.c3.exchange}") String exchange) {
        var topic = new TopicExchange(exchange, true, false);
        var dead = new DirectExchange(QUEUE + ".dlx", true, false);
        var errors = new Queue(DEAD, true);
        var input = QueueBuilder.durable(QUEUE).deadLetterExchange(dead.getName())
                .deadLetterRoutingKey(DEAD).build();
        return new Declarables(topic, dead, input, errors,
                BindingBuilder.bind(input).to(topic).with(AccountEvent.DISABLE),
                BindingBuilder.bind(input).to(topic).with(AccountEvent.REACTIVATE),
                BindingBuilder.bind(errors).to(dead).with(DEAD));
    }

    @RabbitListener(id = "review-account-events", queues = QUEUE)
    public void receive(Message message) throws IOException {
        registry.apply(AccountEvent.parse(mapper, message.getBody(), message.getMessageProperties().getReceivedRoutingKey()));
    }

    @Scheduled(fixedDelayString = "${review.c3.poll-ms:2000}", initialDelayString = "${review.c3.start-ms:2000}")
    public void dispatch() {
        for (int i = 0; i < 25; i++) {
            if (!publisher.publishOne()) break;
        }
    }
}
