package com.northgate.insurance.projection.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.northgate.insurance.projection.internal.adapter.in.messaging.ProjectionFailureClassifier;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ProjectionCheckpointRepositoryAdapter;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.ProjectionCheckpoint;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.ReadModelPostgres;

import tools.jackson.databind.json.JsonMapper;

/** Checkpoint persistence and locking; durable staging of incomplete versions. */
@Testcontainers
class ProjectionCheckpointAndStagingAdapterTest {

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    private static final ProjectionConsumer CONSUMER = ProjectionConsumer.POLICY_READ_MODEL;

    private ReadModelPostgres db;

    @BeforeEach
    void setUp() {
        db = ReadModelPostgres.get();
        db.reset();
    }

    @Test
    void lockCreatesAVersionZeroCheckpointThatAdvancesAndPersists() {
        UUID aggregateId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        var checkpoints = db.checkpoints();

        ProjectionCheckpoint advanced = db.readCommitted().execute(status -> {
            ProjectionCheckpoint initial = checkpoints.lock(CONSUMER, aggregateId, NOW);
            assertThat(initial.lastAppliedVersion()).isZero();
            return checkpoints.advance(initial, eventId, NOW);
        });

        assertThat(advanced.lastAppliedVersion()).isEqualTo(1);
        assertThat(checkpoints.find(CONSUMER, aggregateId)).hasValueSatisfying(stored -> {
            assertThat(stored.lastAppliedVersion()).isEqualTo(1);
            assertThat(stored.lastAppliedEventId()).isEqualTo(eventId);
            assertThat(stored.lastAppliedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void advancingFromAStaleCheckpointFails() {
        UUID aggregateId = UUID.randomUUID();
        var checkpoints = db.checkpoints();

        ProjectionCheckpoint initial = db.readCommitted().execute(status -> checkpoints.lock(CONSUMER, aggregateId, NOW));

        db.readCommitted().executeWithoutResult(status -> checkpoints.advance(
                checkpoints.lock(CONSUMER, aggregateId, NOW), UUID.randomUUID(), NOW));

        assertThatThrownBy(() -> db.readCommitted().executeWithoutResult(
                status -> checkpoints.advance(initial, UUID.randomUUID(), NOW)))
                .isInstanceOf(ProjectionIntegrityException.class);

        assertThat(checkpoints.find(CONSUMER, aggregateId).orElseThrow().lastAppliedVersion()).isEqualTo(1);
    }

    @Test
    void lockSerializesTransactionsOfTheSameAggregate() throws Exception {
        UUID aggregateId = UUID.randomUUID();
        var checkpoints = new ProjectionCheckpointRepositoryAdapter(db.jdbc(), Duration.ofMillis(200));
        var locked = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        // Committed beforehand: only the row lock (not the insert) can serialize.
        db.readCommitted().executeWithoutResult(status -> checkpoints.lock(CONSUMER, aggregateId, NOW));

        try {
            Future<?> holder = executor.submit(() -> db.readCommitted().executeWithoutResult(status -> {
                checkpoints.lock(CONSUMER, aggregateId, NOW);
                locked.countDown();
                sleep(1_000);
            }));

            locked.await(10, TimeUnit.SECONDS);

            // The configured lock timeout bounds the wait, and the consumer
            // classifies the failure as transient (retried, not dead-lettered).
            assertThatThrownBy(() -> db.readCommitted().executeWithoutResult(status -> {
                checkpoints.lock(CONSUMER, aggregateId, NOW);
            })).isInstanceOf(DataAccessException.class)
                    .satisfies(failure -> assertThat(ProjectionFailureClassifier.isTransient(failure)).isTrue());

            holder.get(10, TimeUnit.SECONDS);

            // Another aggregate is never blocked.
            db.readCommitted().executeWithoutResult(status -> checkpoints.lock(CONSUMER, UUID.randomUUID(), NOW));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void stagesEventsDurablyInVersionAndSequenceOrder() {
        var stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");
        var v1 = stream.issue(NOW, "100000.00", "1200.00");
        var staging = db.stagedEvents();

        db.readCommitted().executeWithoutResult(status -> {
            assertThat(staging.stage(CONSUMER, v1.movements(), NOW)).isTrue();
            assertThat(staging.stage(CONSUMER, v1.lifecycle(), NOW)).isTrue();
        });

        var staged = staging.findVersion(CONSUMER, stream.policyId(), 1);

        assertThat(staged).extracting(event -> event.eventSequence()).containsExactly(1, 2);
        assertThat(staged.getFirst().eventId()).isEqualTo(v1.lifecycle().eventId());
        assertThat(staged.getFirst().occurredAt()).isEqualTo(v1.lifecycle().occurredAt());

        JsonMapper json = JsonMapper.builder().build();
        assertThat(json.readTree(staged.get(1).payload())).isEqualTo(json.readTree(v1.movements().payload()));

        db.readCommitted().executeWithoutResult(status -> assertThat(staging.deleteVersion(CONSUMER, stream.policyId(), 1))
                .isEqualTo(2));

        assertThat(staging.findAll(CONSUMER, stream.policyId())).isEmpty();
    }

    @Test
    void aSecondEventCannotTakeAnOccupiedSlot() {
        var stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");
        var lifecycle = stream.issue(NOW, "100000.00", "1200.00").lifecycle();
        var staging = db.stagedEvents();

        db.readCommitted().executeWithoutResult(status -> {
            assertThat(staging.stage(CONSUMER, lifecycle, NOW)).isTrue();
            assertThat(staging.stage(CONSUMER, IntegrationEventFixtures.withNewEventId(lifecycle), NOW)).isFalse();
        });

        assertThat(staging.findVersion(CONSUMER, stream.policyId(), 1))
                .extracting(event -> event.eventId())
                .containsExactly(lifecycle.eventId());
    }

    @Test
    void reportsStalledAggregates() {
        var stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");
        var staging = db.stagedEvents();
        var v1 = stream.issue(NOW, "100000.00", "1200.00");

        db.readCommitted().executeWithoutResult(status -> {
            db.checkpoints().lock(CONSUMER, stream.policyId(), NOW);
            staging.stage(CONSUMER, v1.movements(), NOW);
        });

        var stalled = staging.findStalled(CONSUMER, NOW.plusSeconds(60), 10);

        assertThat(stalled).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.aggregateId()).isEqualTo(stream.policyId());
            assertThat(aggregate.lastAppliedVersion()).isZero();
            assertThat(aggregate.lowestStagedVersion()).isEqualTo(1);
            assertThat(aggregate.stagedEventCount()).isEqualTo(1);
        });

        assertThat(staging.findStalled(CONSUMER, NOW, 10)).isEmpty();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
