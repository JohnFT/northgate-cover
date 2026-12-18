package com.northgate.insurance.projection.internal.adapter.out.persistence;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.requireTransaction;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.timestamp;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.projection.internal.adapter.out.persistence.mappers.ProjectionInfrastructureEntityMapper;
import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.ProjectionCheckpoint;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.ports.ProjectionCheckpointRepositoryInterface;

/**
 * Checkpoints on {@code read_model.projection_checkpoints}.
 *
 * <p>
 * {@link #lock} first inserts the version 0 row if absent
 * ({@code ON CONFLICT DO NOTHING}: a concurrent creator makes this statement
 * wait for its outcome instead of failing), then locks it with
 * {@code SELECT ... FOR UPDATE}. Under READ_COMMITTED both statements see the
 * latest committed row, so the second of two concurrent transactions always
 * reads the checkpoint the first one committed.
 */
public class ProjectionCheckpointRepositoryAdapter implements ProjectionCheckpointRepositoryInterface {

    private static final String ENSURE = """
            INSERT INTO read_model.projection_checkpoints (
                consumer_name, aggregate_type, aggregate_id,
                last_applied_version, created_at, updated_at)
            VALUES (?, ?, ?, 0, ?, ?)
            ON CONFLICT (consumer_name, aggregate_type, aggregate_id) DO NOTHING
            """;

    private static final String SELECT = """
            SELECT consumer_name, aggregate_type, aggregate_id,
                   last_applied_version, last_applied_event_id, last_applied_at,
                   created_at, updated_at
            FROM read_model.projection_checkpoints
            WHERE consumer_name = ?
              AND aggregate_type = ?
              AND aggregate_id = ?
            """;

    private static final String LOCK = SELECT + " FOR UPDATE";

    private static final String ADVANCE = """
            UPDATE read_model.projection_checkpoints
            SET last_applied_version = last_applied_version + 1,
                last_applied_event_id = ?,
                last_applied_at = ?,
                updated_at = GREATEST(created_at, ?)
            WHERE consumer_name = ?
              AND aggregate_type = ?
              AND aggregate_id = ?
              AND last_applied_version = ?
            """;

    /**
     * Transaction-scoped lock wait bound ({@code set_config(..., true)} is
     * {@code SET LOCAL}). A wait beyond it fails with SQLSTATE 55P03, which
     * Spring translates to a transient
     * {@link org.springframework.dao.PessimisticLockingFailureException}: the
     * transaction rolls back and the delivery is retried.
     */
    private static final String SET_LOCK_TIMEOUT = "SELECT set_config('lock_timeout', ?, true)";

    public static final Duration DEFAULT_LOCK_TIMEOUT = Duration.ofSeconds(5);

    private final JdbcTemplate jdbcTemplate;

    private final Duration lockTimeout;

    public ProjectionCheckpointRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, DEFAULT_LOCK_TIMEOUT);
    }

    public ProjectionCheckpointRepositoryAdapter(JdbcTemplate jdbcTemplate, Duration lockTimeout) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
        this.lockTimeout = Objects.requireNonNull(lockTimeout);

        if (lockTimeout.isNegative() || lockTimeout.isZero()) {
            throw new IllegalArgumentException("Lock timeout must be positive");
        }
    }

    @Override
    public ProjectionCheckpoint lock(ProjectionConsumer consumer, UUID aggregateId, Instant now) {

        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");
        Objects.requireNonNull(now, "Current time is required");

        requireTransaction();

        jdbcTemplate.queryForObject(SET_LOCK_TIMEOUT, String.class, lockTimeout.toMillis() + "ms");

        jdbcTemplate.update(
                ENSURE,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId,
                timestamp(now),
                timestamp(now));

        return jdbcTemplate.query(
                LOCK,
                ProjectionInfrastructureEntityMapper.CHECKPOINT_ROW_MAPPER,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId)
                .stream()
                .findFirst()
                .map(entity -> ProjectionInfrastructureEntityMapper.toModel(consumer, entity))
                .orElseThrow(() -> new IllegalStateException("Checkpoint row vanished while locking"));
    }

    @Override
    public Optional<ProjectionCheckpoint> find(ProjectionConsumer consumer, UUID aggregateId) {

        return jdbcTemplate.query(
                SELECT,
                ProjectionInfrastructureEntityMapper.CHECKPOINT_ROW_MAPPER,
                consumer.consumerName(),
                consumer.aggregateType(),
                aggregateId)
                .stream()
                .findFirst()
                .map(entity -> ProjectionInfrastructureEntityMapper.toModel(consumer, entity));
    }

    @Override
    public ProjectionCheckpoint advance(ProjectionCheckpoint current, UUID lastEventId, Instant appliedAt) {

        Objects.requireNonNull(current, "Current checkpoint is required");
        Objects.requireNonNull(lastEventId, "Last event ID is required");
        Objects.requireNonNull(appliedAt, "Application time is required");

        requireTransaction();

        int updated = jdbcTemplate.update(
                ADVANCE,
                lastEventId,
                timestamp(appliedAt),
                timestamp(appliedAt),
                current.consumer().consumerName(),
                current.consumer().aggregateType(),
                current.aggregateId(),
                current.lastAppliedVersion());

        if (updated != 1) {
            throw new ProjectionIntegrityException(
                    "Checkpoint of " + current.aggregateId() + " is no longer at version "
                            + current.lastAppliedVersion());
        }

        return new ProjectionCheckpoint(
                current.consumer(),
                current.aggregateId(),
                current.nextVersion(),
                lastEventId,
                appliedAt);
    }
}
