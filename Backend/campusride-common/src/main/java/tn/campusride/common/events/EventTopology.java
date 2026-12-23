package tn.campusride.common.events;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

/** Un exchange topic commun ; une file durable par consommateur et par evenement, avec sa file d'erreurs .dlq. */
public final class EventTopology {
    public static final String EXCHANGE = "campusride.events";
    private EventTopology() {}

    public static Declarables queue(String queue, String... routingKeys) {
        var topic = new TopicExchange(EXCHANGE, true, false);
        var dead = new DirectExchange(queue + ".dlx", true, false);
        Queue errors = QueueBuilder.durable(queue + ".dlq").build();
        Queue input = QueueBuilder.durable(queue).deadLetterExchange(queue + ".dlx").deadLetterRoutingKey(queue + ".dlq").build();
        var all = new java.util.ArrayList<org.springframework.amqp.core.Declarable>(java.util.List.of(topic, dead, errors, input,
                BindingBuilder.bind(errors).to(dead).with(queue + ".dlq")));
        for (String key : routingKeys) all.add(BindingBuilder.bind(input).to(topic).with(key));
        return new Declarables(all);
    }
}
