package com.northgate.insurance.projection.internal.adapter.out.persistence.mappers;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.instant;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.uuid;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.ProjectionCheckpointEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.StagedEventEntity;
import com.northgate.insurance.projection.internal.application.models.ProjectionCheckpoint;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

public final class ProjectionInfrastructureEntityMapper {

    public static final RowMapper<ProjectionCheckpointEntity> CHECKPOINT_ROW_MAPPER = (rs,
            rowNum) -> new ProjectionCheckpointEntity(
                    rs.getString("consumer_name"),
                    rs.getString("aggregate_type"),
                    uuid(rs, "aggregate_id"),
                    rs.getLong("last_applied_version"),
                    uuid(rs, "last_applied_event_id"),
                    instant(rs, "last_applied_at"),
                    instant(rs, "created_at"),
                    instant(rs, "updated_at"));

    public static final RowMapper<StagedEventEntity> STAGED_EVENT_ROW_MAPPER = (rs, rowNum) -> new StagedEventEntity(
            rs.getString("consumer_name"),
            rs.getString("aggregate_type"),
            uuid(rs, "aggregate_id"),
            rs.getLong("aggregate_version"),
            rs.getInt("event_sequence"),
            nullableInteger(rs, "version_event_count"),
            uuid(rs, "event_id"),
            rs.getString("event_type"),
            rs.getInt("schema_version"),
            instant(rs, "occurred_at"),
            uuid(rs, "correlation_id"),
            uuid(rs, "causation_id"),
            rs.getString("routing_key"),
            rs.getString("payload"),
            instant(rs, "staged_at"));

    private ProjectionInfrastructureEntityMapper() {
    }

    public static ProjectionCheckpoint toModel(ProjectionConsumer consumer, ProjectionCheckpointEntity entity) {
        if (!consumer.consumerName().equals(entity.consumerName())
                || !consumer.aggregateType().equals(entity.aggregateType())) {
            throw new IllegalStateException("Checkpoint belongs to another consumer");
        }

        return new ProjectionCheckpoint(
                consumer,
                entity.aggregateId(),
                entity.lastAppliedVersion(),
                entity.lastAppliedEventId(),
                entity.lastAppliedAt());
    }

    private static Integer nullableInteger(java.sql.ResultSet resultSet, String column)
            throws java.sql.SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }

    /**
     * Rebuilds the envelope as it was accepted (payload as JSON text). The
     * aggregate type is the consumer's storage key, which may differ from the
     * produced identifier ("Quote" for "QUOTE"); both are accepted.
     */
    public static IntegrationEvent toIntegrationEvent(StagedEventEntity entity) {
        return new IntegrationEvent(
                entity.eventId(),
                entity.eventType(),
                entity.schemaVersion(),
                entity.aggregateType(),
                entity.aggregateId(),
                entity.aggregateVersion(),
                entity.eventSequence(),
                entity.versionEventCount(),
                entity.occurredAt(),
                entity.correlationId(),
                entity.causationId(),
                entity.routingKey(),
                entity.payload());
    }
}
