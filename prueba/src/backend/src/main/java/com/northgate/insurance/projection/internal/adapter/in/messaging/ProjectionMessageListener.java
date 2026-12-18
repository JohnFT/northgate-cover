package com.northgate.insurance.projection.internal.adapter.in.messaging;

import java.time.Duration;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.ImmediateRequeueAmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListener;

import com.northgate.insurance.projection.internal.application.exceptions.MalformedEnvelopeException;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionResult;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * RabbitMQ listener of one projection queue (ADR 0004, "Consumers").
 *
 * <p>
 * Runs in a container with {@code AcknowledgeMode.AUTO}, no channel
 * transaction and {@code defaultRequeueRejected=false}:
 * <ul>
 * <li>{@link ProjectionEventProcessorInterface#process} owns and commits
 * its database transaction before returning; returning normally lets the
 * container acknowledge the message. A message is therefore never
 * acknowledged before its projection (or durable staging, or duplicate
 * detection) has committed.</li>
 * <li>Permanent failures are rejected without requeue: the queue's dead
 * letter exchange routes them to the dead letter queue.</li>
 * <li>Transient failures are retried in place with exponential backoff, at
 * most {@code maxAttempts} times, then dead-lettered. There is never an
 * unbounded requeue loop.</li>
 * <li>Interruption (shutdown) requeues the message unprocessed.</li>
 * </ul>
 * Duplicates are harmless: the processor's inbox reports them as DUPLICATE
 * or STALE without changing the read model.
 */
public class ProjectionMessageListener implements MessageListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectionMessageListener.class);

    private final ProjectionConsumer consumer;

    private final ProjectionEventProcessorInterface processor;

    private final IntegrationEventEnvelopeReader reader;

    private final int maxAttempts;

    private final Duration initialBackoff;

    private final Duration maxBackoff;

    public ProjectionMessageListener(
            ProjectionConsumer consumer,
            ProjectionEventProcessorInterface processor,
            IntegrationEventEnvelopeReader reader,
            int maxAttempts,
            Duration initialBackoff,
            Duration maxBackoff) {

        this.consumer = Objects.requireNonNull(consumer);
        this.processor = Objects.requireNonNull(processor);
        this.reader = Objects.requireNonNull(reader);
        this.initialBackoff = Objects.requireNonNull(initialBackoff);
        this.maxBackoff = Objects.requireNonNull(maxBackoff);

        if (maxAttempts < 1) {
            throw new IllegalArgumentException("Maximum attempts must be positive");
        }

        this.maxAttempts = maxAttempts;
    }

    @Override
    public void onMessage(Message message) {

        IntegrationEvent event;

        try {
            event = reader.read(message.getBody());
            requireMatchingMessageId(message, event);
        } catch (MalformedEnvelopeException exception) {
            LOGGER.error("[{}] Dead-lettering malformed message (messageId={}): {}",
                    consumer.consumerName(), message.getMessageProperties().getMessageId(),
                    exception.getMessage());
            throw new AmqpRejectAndDontRequeueException("Malformed integration event", exception);
        }

        try (var eventScope = MDC.putCloseable("eventId", event.eventId().toString());
                var correlationScope = MDC.putCloseable("correlationId", event.correlationId().toString())) {

            processWithRetry(event);
        }
    }

    private void processWithRetry(IntegrationEvent event) {

        Duration backoff = initialBackoff;

        for (int attempt = 1; ; attempt++) {
            try {
                ProjectionResult result = processor.process(consumer, event);

                log(event, result);

                return;

            } catch (RuntimeException failure) {

                boolean transientFailure = ProjectionFailureClassifier.isTransient(failure);

                if (!transientFailure) {
                    LOGGER.error("[{}] Permanent failure projecting {} {} v{} seq {}; dead-lettering: {}",
                            consumer.consumerName(), event.eventType(), event.aggregateId(),
                            event.aggregateVersion(), event.eventSequence(), failure.toString());
                    throw new AmqpRejectAndDontRequeueException("Permanent projection failure", failure);
                }

                if (attempt >= maxAttempts) {
                    LOGGER.error("[{}] Transient failure projecting {} persisted after {} attempts; "
                            + "dead-lettering: {}", consumer.consumerName(), event.eventId(), attempt,
                            failure.toString());
                    throw new AmqpRejectAndDontRequeueException("Transient projection failure exhausted retries",
                            failure);
                }

                LOGGER.warn("[{}] Transient failure projecting {} (attempt {}/{}), retrying in {} ms: {}",
                        consumer.consumerName(), event.eventId(), attempt, maxAttempts, backoff.toMillis(),
                        failure.getClass().getSimpleName());

                sleep(backoff);

                backoff = backoff.multipliedBy(2).compareTo(maxBackoff) > 0 ? maxBackoff : backoff.multipliedBy(2);
            }
        }
    }

    private static void sleep(Duration backoff) {
        try {
            Thread.sleep(backoff);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            // Not processed and not a failure: give it back to the queue.
            throw new ImmediateRequeueAmqpException("Interrupted while backing off", exception);
        }
    }

    private void log(IntegrationEvent event, ProjectionResult result) {
        if (result.hasGaps()) {
            LOGGER.info("[{}] {} {} v{} seq {} -> {} (applied up to v{}, missing {}, incomplete {})",
                    consumer.consumerName(), event.eventType(), event.aggregateId(), event.aggregateVersion(),
                    event.eventSequence(), result.outcome(), result.lastAppliedVersion(),
                    result.missingVersions(), result.incompleteVersions());
        } else {
            LOGGER.debug("[{}] {} {} v{} seq {} -> {} (applied up to v{})",
                    consumer.consumerName(), event.eventType(), event.aggregateId(), event.aggregateVersion(),
                    event.eventSequence(), result.outcome(), result.lastAppliedVersion());
        }
    }

    private static void requireMatchingMessageId(Message message, IntegrationEvent event) {
        String messageId = message.getMessageProperties().getMessageId();

        if (messageId != null && !messageId.equals(event.eventId().toString())) {
            throw new MalformedEnvelopeException("AMQP messageId " + messageId
                    + " does not match the envelope eventId " + event.eventId());
        }
    }
}
