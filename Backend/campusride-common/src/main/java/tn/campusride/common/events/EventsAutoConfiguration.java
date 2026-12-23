package tn.campusride.common.events;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration",
        "org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration",
        "tn.campusride.common.security.SecurityAutoConfiguration"})
@ConditionalOnBean(JdbcTemplate.class)
@EnableScheduling
public class EventsAutoConfiguration {

    @Bean
    InitializingBean eventTables(JdbcTemplate db) {
        return () -> {
            db.execute("""
                CREATE TABLE IF NOT EXISTS outbox_events (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY, event_id CHAR(36) NOT NULL UNIQUE,
                  routing_key VARCHAR(100) NOT NULL, payload TEXT NOT NULL, user_token TEXT NULL,
                  created_at TIMESTAMP NOT NULL, published_at TIMESTAMP NULL)""");
            db.execute("""
                CREATE TABLE IF NOT EXISTS processed_events (
                  event_id CHAR(36) NOT NULL PRIMARY KEY, event_type VARCHAR(100) NOT NULL,
                  processed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)""");
        };
    }

    @Bean
    EventPublisher eventPublisher(JdbcTemplate db, JsonMapper json) { return new EventPublisher(db, json); }

    @Bean
    EventHandler eventHandler(JdbcTemplate db, JsonMapper json, PlatformTransactionManager manager,
                              JwtDecoder decoder, JwtAuthenticationConverter converter) {
        return new EventHandler(db, json, new TransactionTemplate(manager), decoder, converter);
    }

    @Bean
    TopicExchange campusrideExchange() { return new TopicExchange(EventTopology.EXCHANGE, true, false); }

    @Bean
    @ConditionalOnProperty(name = "campusride.events.dispatch", havingValue = "true", matchIfMissing = true)
    OutboxDispatcher outboxDispatcher(JdbcTemplate db, RabbitTemplate rabbit, PlatformTransactionManager manager,
                                      ConnectionFactory connections) {
        if (connections instanceof CachingConnectionFactory caching) {
            caching.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        }
        return new OutboxDispatcher(db, rabbit, new TransactionTemplate(manager));
    }
}
