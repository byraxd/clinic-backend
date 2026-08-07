package com.clinic.visittracker.config;

import com.clinic.visittracker.messaging.VisitEventsTopology;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RabbitConfig {

    /**
     * Declared idempotently by the auto-configured RabbitAdmin on the first
     * connection (exchange declaration is a no-op when it already exists).
     */
    @Bean
    public TopicExchange visitEventsExchange() {
        return ExchangeBuilder.topicExchange(VisitEventsTopology.EXCHANGE).durable(true).build();
    }
}
