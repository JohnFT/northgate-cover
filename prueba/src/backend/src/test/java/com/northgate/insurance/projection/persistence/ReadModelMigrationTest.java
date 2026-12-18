package com.northgate.insurance.projection.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.ReadModelPostgres;

/** V22 on an isolated PostgreSQL: structure, constraints and immutability. */
@Testcontainers
class ReadModelMigrationTest {

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    private ReadModelPostgres db;

    @BeforeEach
    void setUp() {
        db = ReadModelPostgres.get();
        db.reset();
    }

    @Test
    void migrationV22IsApplied() {
        String state = db.jdbc().queryForObject(
                "SELECT success::text FROM public.flyway_schema_history WHERE version = '22'", String.class);

        assertThat(state).isEqualTo("true");
    }

    @Test
    void createsEveryReadModelTable() {
        var tables = db.jdbc().queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'read_model'",
                String.class);

        assertThat(tables).containsExactlyInAnyOrder(
                "quote_summary",
                "policy_summary",
                "policy_details",
                "policy_version_view",
                "premium_movement_view",
                "processed_events",
                "projection_checkpoints",
                "projection_staged_events");
    }

    @Test
    void readModelHasNoForeignKeyToTheWriteModel() {
        Long crossSchemaKeys = db.jdbc().queryForObject("""
                SELECT COUNT(*)
                FROM pg_constraint c
                JOIN pg_class source ON source.oid = c.conrelid
                JOIN pg_namespace source_ns ON source_ns.oid = source.relnamespace
                JOIN pg_class target ON target.oid = c.confrelid
                JOIN pg_namespace target_ns ON target_ns.oid = target.relnamespace
                WHERE c.contype = 'f'
                  AND source_ns.nspname = 'read_model'
                  AND target_ns.nspname <> 'read_model'
                """, Long.class);

        assertThat(crossSchemaKeys).isZero();
    }

    @Test
    void monetaryColumnsUseNumeric19Scale2AndBusinessDatesUseDate() {
        var money = db.jdbc().queryForList("""
                SELECT table_name || '.' || column_name
                FROM information_schema.columns
                WHERE table_schema = 'read_model'
                  AND column_name IN ('insured_value', 'annual_premium', 'net_premium', 'amount')
                  AND NOT (data_type = 'numeric' AND numeric_precision = 19 AND numeric_scale = 2)
                """, String.class);

        var dates = db.jdbc().queryForList("""
                SELECT table_name || '.' || column_name
                FROM information_schema.columns
                WHERE table_schema = 'read_model'
                  AND column_name IN ('start_date', 'end_date', 'effective_date', 'cancellation_effective_date')
                  AND data_type <> 'date'
                """, String.class);

        assertThat(money).isEmpty();
        assertThat(dates).isEmpty();
    }

    @Test
    void policyVersionAndMovementHistoryIsImmutableButTruncatable() {
        issuePolicy();

        assertThatThrownBy(() -> db.jdbc().update(
                "UPDATE read_model.policy_version_view SET reason = 'changed'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(() -> db.jdbc().update("DELETE FROM read_model.policy_version_view"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(() -> db.jdbc().update(
                "UPDATE read_model.premium_movement_view SET amount = 0"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(() -> db.jdbc().update("DELETE FROM read_model.premium_movement_view"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(() -> db.jdbc().update(
                "UPDATE read_model.processed_events SET disposition = 'STALE'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");

        db.reset();

        assertThat(db.count("policy_version_view")).isZero();
        assertThat(db.count("premium_movement_view")).isZero();
        assertThat(db.count("processed_events")).isZero();
    }

    @Test
    void checkpointAdvancesOneVersionAtATimeOnly() {
        UUID aggregateId = UUID.randomUUID();

        db.readCommitted().executeWithoutResult(status -> db.checkpoints().lock(
                ProjectionConsumer.POLICY_READ_MODEL, aggregateId, NOW));

        assertThatThrownBy(() -> db.jdbc().update("""
                UPDATE read_model.projection_checkpoints
                SET last_applied_version = 2, last_applied_event_id = gen_random_uuid(), last_applied_at = now()
                WHERE aggregate_id = ?
                """, aggregateId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("exactly one version");

        assertThatThrownBy(() -> db.jdbc().update(
                "DELETE FROM read_model.projection_checkpoints WHERE aggregate_id = ?", aggregateId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void quoteSummaryRejectsStoredExpiredStatusAndInconsistentIssuance() {
        String insert = """
                INSERT INTO read_model.quote_summary (
                    quote_id, business_name, business_type, insured_value, annual_premium, currency,
                    start_date, created_at, expires_at, lifecycle_status, review_status, reviewed_at,
                    market_id, market_version, policy_id, issued_at, aggregate_version, last_event_id,
                    projected_at)
                VALUES (gen_random_uuid(), 'Shop', 'OFFICE', 1000, 150, 'EUR', DATE '2027-02-01',
                    now(), now() + interval '1 day', ?, 'NOT_REQUIRED', NULL, 'M', 1, ?, NULL, 1,
                    gen_random_uuid(), now())
                """;

        assertThatThrownBy(() -> db.jdbc().update(insert, "EXPIRED", null))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> db.jdbc().update(insert, "ISSUED", null))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(db.jdbc().update(insert, "OPEN", null)).isEqualTo(1);
    }

    @Test
    void policyNumberIsUnique() {
        var first = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");
        var second = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");

        var processor = db.processor(Clock.fixed(NOW, ZoneOffset.UTC));

        first.issue(NOW, "100000.00", "1200.00").inOrder()
                .forEach(event -> processor.process(ProjectionConsumer.POLICY_READ_MODEL, event));

        var duplicateNumber = second.issue(NOW, "100000.00", "1200.00");
        processor.process(ProjectionConsumer.POLICY_READ_MODEL, duplicateNumber.movements());

        assertThatThrownBy(() -> processor.process(ProjectionConsumer.POLICY_READ_MODEL, duplicateNumber.lifecycle()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(db.count("policy_summary")).isEqualTo(1);
    }

    private void issuePolicy() {
        var stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000042");
        var processor = db.processor(Clock.fixed(NOW, ZoneOffset.UTC));

        stream.issue(NOW, "100000.00", "1200.00").inOrder()
                .forEach(event -> processor.process(ProjectionConsumer.POLICY_READ_MODEL, event));
    }
}
