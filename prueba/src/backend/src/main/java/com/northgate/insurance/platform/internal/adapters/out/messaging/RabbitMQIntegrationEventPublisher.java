package com.northgate.insurance.platform.internal.adapters.out.messaging;

import java.time.Duration;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.northgate.insurance.platform.internal.application.exceptions.MessagingSerializationException;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationResult;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventPublisherInterface;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Publishes integration events with correlated publisher confirms and
 * mandatory returns (ADR 0004).
 *
 * <p>
 * Requires {@code spring.rabbitmq.publisher-confirm-type=correlated},
 * {@code spring.rabbitmq.publisher-returns=true} and
 * {@code spring.rabbitmq.template.mandatory=true}. Each attempt uses new
 * {@link CorrelationData}. Spring AMQP sets
 * {@link CorrelationData#getReturned()} before it completes the confirm
 * future, so after an ACK a non-null returned message reliably means the
 * broker could not route it; no sleep or second wait is needed.
 *
 * <p>
 * Outcomes: ACK and not returned is CONFIRMED; ACK and returned is
 * UNROUTABLE; NACK is REJECTED; no confirm within {@code confirmTimeout} is
 * TIMEOUT; a send or channel failure is TRANSPORT_ERROR; an interrupted wait
 * is INTERRUPTED and the interrupt flag is restored. TIMEOUT and
 * TRANSPORT_ERROR are ambiguous (the broker may hold the message), which is
 * why delivery is at-least-once.
 */
public class RabbitMQIntegrationEventPublisher implements IntegrationEventPublisherInterface {

    static final String HEADER_SCHEMA_VERSION = "x-schema-version";
    static final String HEADER_AGGREGATE_TYPE = "x-aggregate-type";
    static final String HEADER_AGGREGATE_ID = "x-aggregate-id";
    static final String HEADER_AGGREGATE_VERSION = "x-aggregate-version";
    static final String HEADER_EVENT_SEQUENCE = "x-event-sequence";
    static final String HEADER_VERSION_EVENT_COUNT = "x-version-event-count";
    static final String HEADER_CAUSATION_ID = "x-causation-id";

    private static final String APPLICATION_ID = "northgate-backend";

    private final RabbitTemplate rabbitTemplate;

    private final IntegrationEventSerializerInterface serializer;

    private final String exchange;

    private final Duration confirmTimeout;

    public RabbitMQIntegrationEventPublisher(
            RabbitTemplate rabbitTemplate,
            IntegrationEventSerializerInterface serializer,
            String exchange,
            Duration confirmTimeout) {

        this.rabbitTemplate = Objects.requireNonNull(rabbitTemplate);
        this.serializer = Objects.requireNonNull(serializer);
        this.exchange = Objects.requireNonNull(exchange);
        this.confirmTimeout = Objects.requireNonNull(confirmTimeout);

        if (!rabbitTemplate.isMandatoryFor(null)) {
            throw new IllegalStateException(
                    "RabbitTemplate must publish with mandatory=true so unroutable events are returned");
        }
    }

    @Override
    public PublicationResult publish(IntegrationEvent event) {

        Objects.requireNonNull(event, "Event is required");

        Message message;

        try {
            message = toMessage(event);
        } catch (MessagingSerializationException exception) {
            return PublicationResult.failure(
                    PublicationStatus.SERIALIZATION_ERROR,
                    "Integration event cannot be serialized");
        }

        CorrelationData correlation = new CorrelationData(
                event.eventId() + ":" + UUID.randomUUID());

        try {
            rabbitTemplate.send(exchange, event.routingKey(), message, correlation);
        } catch (AmqpException exception) {
            return PublicationResult.failure(
                    PublicationStatus.TRANSPORT_ERROR,
                    "Send failed: " + exception.getClass().getSimpleName());
        }

        CorrelationData.Confirm confirm;

        try {
            confirm = correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return PublicationResult.failure(
                    PublicationStatus.INTERRUPTED,
                    "Interrupted while waiting for the broker confirmation");
        } catch (TimeoutException exception) {
            return PublicationResult.failure(
                    PublicationStatus.TIMEOUT,
                    "No broker confirmation within " + confirmTimeout.toMillis() + " ms");
        } catch (ExecutionException exception) {
            return PublicationResult.failure(
                    PublicationStatus.TRANSPORT_ERROR,
                    "Confirmation failed: " + exception.getCause().getClass().getSimpleName());
        }

        if (!confirm.ack()) {
            return PublicationResult.failure(
                    PublicationStatus.REJECTED,
                    "Broker negative acknowledgement"
                            + (confirm.reason() == null ? "" : ": " + confirm.reason()));
        }

        ReturnedMessage returned = correlation.getReturned();

        if (returned != null) {
            return PublicationResult.failure(
                    PublicationStatus.UNROUTABLE,
                    "Returned by broker (" + returned.getReplyCode() + " " + returned.getReplyText()
                            + ") for routing key " + event.routingKey());
        }

        return PublicationResult.confirmed();
    }

    private Message toMessage(IntegrationEvent event) {

        byte[] body = serializer.serialize(event);

        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding("UTF-8");
        properties.setMessageId(event.eventId().toString());
        properties.setCorrelationId(event.correlationId().toString());
        properties.setType(event.eventType());
        properties.setAppId(APPLICATION_ID);
        properties.setTimestamp(Date.from(event.occurredAt()));
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setHeader(HEADER_SCHEMA_VERSION, event.schemaVersion());
        properties.setHeader(HEADER_AGGREGATE_TYPE, event.aggregateType());
        properties.setHeader(HEADER_AGGREGATE_ID, event.aggregateId().toString());
        properties.setHeader(HEADER_AGGREGATE_VERSION, event.aggregateVersion());
        properties.setHeader(HEADER_EVENT_SEQUENCE, event.eventSequence());
        properties.setHeader(HEADER_CAUSATION_ID, event.causationId().toString());

        if (event.versionEventCount() != null) {
            properties.setHeader(HEADER_VERSION_EVENT_COUNT, event.versionEventCount());
        }

        return new Message(body, properties);
    }
}
