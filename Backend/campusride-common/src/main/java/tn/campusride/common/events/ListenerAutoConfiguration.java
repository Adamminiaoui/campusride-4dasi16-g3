package tn.campusride.common.events;

import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.context.annotation.Bean;

/** Declaree avant celle de Spring Boot, qui cree sinon sa propre fabrique du meme nom, sans reessais limites. */
@AutoConfiguration
@AutoConfigureBefore(name = "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration")
public class ListenerAutoConfiguration {
    /** 3 essais (1 s puis 2 s), puis rejet : le message part dans la file .dlq, jamais perdu. */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connections,
            org.springframework.core.env.Environment env) {
        var factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connections);
        factory.setDefaultRequeueRejected(false);
        factory.setMissingQueuesFatal(false);
        factory.setPrefetchCount(10);
        factory.setAutoStartup(env.getProperty("campusride.events.listen", Boolean.class, true));
        factory.setAdviceChain(RetryInterceptorBuilder.stateless().maxRetries(2)
                .backOffOptions(1000, 2.0, 5000).recoverer(new RejectAndDontRequeueRecoverer()).build());
        return factory;
    }
}
