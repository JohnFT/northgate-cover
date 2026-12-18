package com.northgate.insurance.sync.internal.adapter.configuration;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.sync.internal.adapter.in.messaging.SimpleEventListener;
import com.northgate.insurance.sync.internal.application.SimpleEventImporter;

import tools.jackson.databind.ObjectMapper;

/**
 * Import of the simple backend's events. The importer always exists; the queue
 * and its consumer only with {@code northgate.sync.simple.enabled=true}
 * ({@code SIMPLE_SYNC_ENABLED}). The queue is declared with the same arguments
 * as the simple backend declares it.
 */
@Configuration(proxyBeanMethods = false)
class SimpleSyncConfiguration {

    static final String QUEUE = "northgate.sync.from-simple";
    static final String DEAD_LETTER_ROUTING_KEY = "sync.from-simple.failed";

    @Bean
    SimpleEventImporter simpleEventImporter(JdbcTemplate jdbc, ObjectMapper json) {
        return new SimpleEventImporter(jdbc, json);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "northgate.sync.simple", name = "enabled", havingValue = "true")
    static class Messaging {

        @Bean
        Declarables simpleSyncTopology(@Value("${northgate.platform.messaging.exchange}") String exchange,
                @Value("${northgate.platform.messaging.dead-letter-exchange}") String deadLetterExchange) {
            var events = new TopicExchange(exchange, true, false);
            var deadLetters = new DirectExchange(deadLetterExchange, true, false);
            var queue = QueueBuilder.durable(QUEUE).deadLetterExchange(deadLetterExchange)
                    .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY).build();
            var failed = QueueBuilder.durable(QUEUE + ".dlq").build();
            return new Declarables(queue, failed,
                    BindingBuilder.bind(queue).to(events).with("simple.#"),
                    BindingBuilder.bind(failed).to(deadLetters).with(DEAD_LETTER_ROUTING_KEY));
        }

        /** One consumer: events of one aggregate must be applied in order. */
        @Bean
        SimpleMessageListenerContainer simpleSyncListenerContainer(ConnectionFactory connectionFactory,
                SimpleEventImporter importer) {
            var container = new SimpleMessageListenerContainer(connectionFactory);
            container.setQueueNames(QUEUE);
            container.setMessageListener(new SimpleEventListener(importer));
            container.setAcknowledgeMode(AcknowledgeMode.AUTO);
            container.setDefaultRequeueRejected(false);
            container.setConcurrentConsumers(1);
            container.setMissingQueuesFatal(false);
            return container;
        }
    }
}
