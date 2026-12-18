package com.northgate.insurance.projection.internal.adapter.out.persistence;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.requireTransaction;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.timestamp;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.projection.internal.application.models.InboxDisposition;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.ports.ProcessedEventRepositoryInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Inbox on {@code read_model.processed_events}.
 *
 * <p>
 * JDBC rather than JPA for the same reasons as ADR 0002: the protocol relies
 * on the row count of {@code INSERT ... ON CONFLICT DO NOTHING} and on
 * statement order, and must not raise a unique violation (which would abort
 * the PostgreSQL transaction). The statement runs on the connection of the
 * surrounding transaction.
 */
public class ProcessedEventRepositoryAdapter implements ProcessedEventRepositoryInterface {

    private static final String INSERT = """
            INSERT INTO read_model.processed_events (
                consumer_name, event_id, event_type, schema_version,
                aggregate_type, aggregate_id, aggregate_version, event_sequence,
                occurred_at, correlation_id, causation_id, routing_key,
                disposition, processed_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (consumer_name, event_id) DO NOTHING
            """;

    private static final String EXISTS = """
            SELECT EXISTS (
                SELECT 1
                FROM read_model.processed_events
                WHERE consumer_name = ?
                  AND event_id = ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public ProcessedEventRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    @Override
    public boolean register(
            ProjectionConsumer consumer,
            IntegrationEvent event,
            InboxDisposition disposition,
            Instant processedAt) {

        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(disposition, "Disposition is required");
        Objects.requireNonNull(processedAt, "Processing time is required");

        requireTransaction();

        int inserted = jdbcTemplate.update(
                INSERT,
                consumer.consumerName(),
                event.eventId(),
                event.eventType(),
                event.schemaVersion(),
                event.aggregateType(),
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventSequence(),
                timestamp(event.occurredAt()),
                event.correlationId(),
                event.causationId(),
                event.routingKey(),
                disposition.name(),
                timestamp(processedAt));

        return inserted == 1;
    }

    @Override
    public boolean contains(ProjectionConsumer consumer, UUID eventId) {

        Boolean exists = jdbcTemplate.queryForObject(
                EXISTS,
                Boolean.class,
                consumer.consumerName(),
                eventId);

        return Boolean.TRUE.equals(exists);
    }
}
