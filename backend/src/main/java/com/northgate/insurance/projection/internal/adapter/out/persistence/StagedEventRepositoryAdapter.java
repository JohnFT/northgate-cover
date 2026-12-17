package com.northgate.insurance.projection.internal.adapter.out.persistence;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.instant;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.requireTransaction;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.timestamp;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.uuid;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.projection.internal.adapter.out.persistence.mappers.ProjectionInfrastructureEntityMapper;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.StalledAggregate;
import com.northgate.insurance.projection.internal.application.ports.StagedEventRepositoryInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Durable staging on {@code read_model.projection_staged_events}. */
public class StagedEventRepositoryAdapter implements StagedEventRepositoryInterface {

    private static final String COLUMNS = """
            consumer_name, aggregate_type, aggregate_id, aggregate_version,
            event_sequence, version_event_count, event_id, event_type,
            schema_version, occurred_at, correlation_id, causation_id,
            routing_key, payload::text AS payload, staged_at
            """;

    private static final String INSERT = """
            INSERT INTO read_model.projection_staged_events (
                consumer_name, aggregate_type, aggregate_id, aggregate_version,
                event_sequence, version_event_count, event_id, event_type,
                schema_version, occurred_at, correlation_id, causation_id,
                routing_key, payload, staged_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
            ON CONFLICT DO NOTHING
            """;

    private static final String FIND_VERSION = "SELECT " + COLUMNS + """
            FROM read_model.projection_staged_events
            WHERE consumer_name = ?
              AND aggregate_type = ?
              AND aggregate_id = ?
              AND aggregate_version = ?
            ORDER BY event_sequence
            """;

    private static final String FIND_ALL = "SELECT " + COLUMNS + """
            FROM read_model.projection_staged_events
            WHERE consumer_name = ?
              AND aggregate_type = ?
              AND aggregate_id = ?
            ORDER BY aggregate_version, event_sequence
            """;

    private static final String DELETE_VERSION = """
            DELETE FROM read_model.projection_staged_events
            WHERE consumer_name = ?
              AND aggregate_type = ?
              AND aggregate_id = ?
              AND aggregate_version = ?
            """;

    private static final String FIND_STALLED = """
            SELECT s.aggregate_id,
                   COALESCE(c.last_applied_version, 0) AS last_applied_version,
                   MIN(s.aggregate_version) AS lowest_staged_version,
                   MAX(s.aggregate_version) AS highest_staged_version,
                   COUNT(*) AS staged_event_count,
                   MIN(s.staged_at) AS oldest_staged_at
            FROM read_model.projection_staged_events s
            LEFT JOIN read_model.projection_checkpoints c
                   ON c.consumer_name = s.consumer_name
                  AND c.aggregate_type = s.aggregate_type
                  AND c.aggregate_id = s.aggregate_id
            WHERE s.consumer_name = ?
              AND s.aggregate_type = ?
            GROUP BY s.aggregate_id, c.last_applied_version
            HAVING MIN(s.staged_at) < ?
            ORDER BY MIN(s.staged_at), s.aggregate_id
            LIMIT ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public StagedEventRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    @Override
    public boolean stage(ProjectionConsumer consumer, IntegrationEvent event, Instant stagedAt) {

        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(stagedAt, "Staging time is required");

        requireTransaction();

        int inserted = jdbcTemplate.update(
                INSERT,
                consumer.consumerName(),
                // Storage key, not the produced identifier ("Quote" vs "QUOTE").
                consumer.aggregateType(),
                event.aggregateId(),
                event.aggregateVersion(),
                event.eventSequence(),
                event.versionEventCount(),
                event.eventId(),
                event.eventType(),
                event.schemaVersion(),
                timestamp(event.occurredAt()),
                event.correlationId(),
                event.causationId(),
                event.routingKey(),
                event.payload(),
                timestamp(stagedAt));

        return inserted == 1;
    }

    @Override
    public List<IntegrationEvent> findVersion(ProjectionConsumer consumer, UUID aggregateId, long aggregateVersion) {

        return jdbcTemplate.query(
                FIND_VERSION,
                ProjectionInfrastructureEntityMapper.STAGED_EVENT_ROW_MAPPER,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId,
                aggregateVersion)
                .stream()
                .map(ProjectionInfrastructureEntityMapper::toIntegrationEvent)
                .toList();
    }

    @Override
    public List<IntegrationEvent> findAll(ProjectionConsumer consumer, UUID aggregateId) {

        return jdbcTemplate.query(
                FIND_ALL,
                ProjectionInfrastructureEntityMapper.STAGED_EVENT_ROW_MAPPER,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId)
                .stream()
                .map(ProjectionInfrastructureEntityMapper::toIntegrationEvent)
                .toList();
    }

    @Override
    public int deleteVersion(ProjectionConsumer consumer, UUID aggregateId, long aggregateVersion) {

        requireTransaction();

        return jdbcTemplate.update(
                DELETE_VERSION,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId,
                aggregateVersion);
    }

    @Override
    public List<StalledAggregate> findStalled(ProjectionConsumer consumer, Instant stagedBefore, int limit) {

        Objects.requireNonNull(stagedBefore, "Threshold is required");

        if (limit < 1) {
            throw new IllegalArgumentException("Limit must be positive");
        }

        return jdbcTemplate.query(
                FIND_STALLED,
                (rs, rowNum) -> new StalledAggregate(
                        consumer,
                        uuid(rs, "aggregate_id"),
                        rs.getLong("last_applied_version"),
                        rs.getLong("lowest_staged_version"),
                        rs.getLong("highest_staged_version"),
                        rs.getInt("staged_event_count"),
                        instant(rs, "oldest_staged_at")),
                consumer.consumerName(),
                consumer.aggregateType(),
                timestamp(stagedBefore),
                limit);
    }
}
