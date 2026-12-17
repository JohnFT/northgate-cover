package com.northgate.insurance.platform.internal.configuration;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RabbitMQConfiguration {

        @Bean
        Declarables messagingTopology(
                        MessagingProperties properties) {

                var eventsExchange = new TopicExchange(
                                properties.exchange(),
                                true,
                                false);

                var deadLetterExchange = new DirectExchange(
                                properties.deadLetterExchange(),
                                true,
                                false);

                var quote = properties.quote();
                var policy = properties.policy();

                var quoteQueue = projectionQueue(
                                quote,
                                properties.deadLetterExchange());

                var policyQueue = projectionQueue(
                                policy,
                                properties.deadLetterExchange());

                var quoteDeadLetterQueue = QueueBuilder
                                .durable(quote.deadLetterQueue())
                                .build();

                var policyDeadLetterQueue = QueueBuilder
                                .durable(policy.deadLetterQueue())
                                .build();

                return new Declarables(

                                eventsExchange,
                                deadLetterExchange,

                                quoteQueue,
                                policyQueue,

                                quoteDeadLetterQueue,
                                policyDeadLetterQueue,

                                BindingBuilder.bind(quoteQueue)
                                                .to(eventsExchange)
                                                .with(quote.routingKey()),

                                BindingBuilder.bind(policyQueue)
                                                .to(eventsExchange)
                                                .with(policy.routingKey()),

                                BindingBuilder.bind(quoteDeadLetterQueue)
                                                .to(deadLetterExchange)
                                                .with(quote.deadLetterRoutingKey()),

                                BindingBuilder.bind(policyDeadLetterQueue)
                                                .to(deadLetterExchange)
                                                .with(policy.deadLetterRoutingKey()));
        }

        private Queue projectionQueue(
                        MessagingProperties.QueueProperties properties,
                        String deadLetterExchange) {

                return QueueBuilder
                                .durable(properties.queue())
                                .deadLetterExchange(deadLetterExchange)
                                .deadLetterRoutingKey(
                                                properties.deadLetterRoutingKey())
                                .build();
        }
}