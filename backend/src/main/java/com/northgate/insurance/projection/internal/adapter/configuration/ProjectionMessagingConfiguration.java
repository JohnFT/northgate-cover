package com.northgate.insurance.projection.internal.adapter.configuration;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.projection.internal.adapter.in.messaging.IntegrationEventEnvelopeReader;
import com.northgate.insurance.projection.internal.adapter.in.messaging.ProjectionMessageListener;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;

/**
 * RabbitMQ consumers of the projection queues, created only with
 * {@code northgate.projection.consumers.enabled=true}
 * ({@code PROJECTION_CONSUMERS_ENABLED}).
 *
 * <p>
 * Containers acknowledge automatically after the listener returns (the
 * projection transaction has committed by then), never use a channel
 * transaction, and reject failed messages without requeue so they reach the
 * dead letter queue. A broker that is down at startup does not stop the
 * application: the containers keep reconnecting in the background.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "northgate.projection.consumers", name = "enabled", havingValue = "true")
class ProjectionMessagingConfiguration {

    @Bean
    IntegrationEventEnvelopeReader integrationEventEnvelopeReader() {
        return new IntegrationEventEnvelopeReader();
    }

    @Bean
    SimpleMessageListenerContainer quoteProjectionListenerContainer(
            ConnectionFactory connectionFactory,
            ProjectionEventProcessorInterface processor,
            IntegrationEventEnvelopeReader reader,
            ProjectionProperties properties) {

        return container(connectionFactory, properties, properties.consumers().quoteQueue(),
                listener(ProjectionConsumer.QUOTE_SUMMARY, processor, reader, properties));
    }

    @Bean
    SimpleMessageListenerContainer policyProjectionListenerContainer(
            ConnectionFactory connectionFactory,
            ProjectionEventProcessorInterface processor,
            IntegrationEventEnvelopeReader reader,
            ProjectionProperties properties) {

        return container(connectionFactory, properties, properties.consumers().policyQueue(),
                listener(ProjectionConsumer.POLICY_READ_MODEL, processor, reader, properties));
    }

    private static ProjectionMessageListener listener(
            ProjectionConsumer consumer,
            ProjectionEventProcessorInterface processor,
            IntegrationEventEnvelopeReader reader,
            ProjectionProperties properties) {

        var consumers = properties.consumers();

        return new ProjectionMessageListener(
                consumer,
                processor,
                reader,
                consumers.maxAttempts(),
                consumers.initialBackoff(),
                consumers.maxBackoff());
    }

    private static SimpleMessageListenerContainer container(
            ConnectionFactory connectionFactory,
            ProjectionProperties properties,
            String queue,
            ProjectionMessageListener listener) {

        var consumers = properties.consumers();

        var container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(queue);
        container.setMessageListener(listener);
        container.setAcknowledgeMode(AcknowledgeMode.AUTO);
        container.setChannelTransacted(false);
        container.setDefaultRequeueRejected(false);
        container.setConcurrentConsumers(consumers.concurrency());
        container.setMaxConcurrentConsumers(Math.max(consumers.concurrency(), consumers.maxConcurrency()));
        container.setPrefetchCount(consumers.prefetch());
        container.setMissingQueuesFatal(false);
        container.setShutdownTimeout(10_000);

        return container;
    }
}
