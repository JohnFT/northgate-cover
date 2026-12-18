package com.northgate.simple.sync.config;

import com.northgate.simple.config.SimpleProperties;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * RabbitMQ topology of the two-way sync. Exchanges are declared exactly as the
 * main backend declares them, so the declarations are interchangeable.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class SyncConfig {

    @Bean
    Declarables syncTopology(SimpleProperties properties) {
        var sync = properties.sync();
        var events = new TopicExchange(sync.exchange(), true, false);
        var deadLetters = new DirectExchange(sync.deadLetterExchange(), true, false);
        var incoming = queue(sync.queue(), sync.deadLetterExchange(), "simple.sync.failed");
        var outgoing = queue(sync.targetQueue(), sync.deadLetterExchange(), "sync.from-simple.failed");
        var incomingFailed = QueueBuilder.durable(sync.queue() + ".dlq").build();
        var outgoingFailed = QueueBuilder.durable(sync.targetQueue() + ".dlq").build();
        return new Declarables(events, deadLetters, incoming, outgoing, incomingFailed, outgoingFailed,
                BindingBuilder.bind(incoming).to(events).with("quote.#"),
                BindingBuilder.bind(incoming).to(events).with("policy.#"),
                BindingBuilder.bind(outgoing).to(events).with(sync.publishPrefix() + "#"),
                BindingBuilder.bind(incomingFailed).to(deadLetters).with("simple.sync.failed"),
                BindingBuilder.bind(outgoingFailed).to(deadLetters).with("sync.from-simple.failed"));
    }

    private static Queue queue(String name, String deadLetterExchange, String deadLetterRoutingKey) {
        return QueueBuilder.durable(name).deadLetterExchange(deadLetterExchange)
                .deadLetterRoutingKey(deadLetterRoutingKey).build();
    }
}
