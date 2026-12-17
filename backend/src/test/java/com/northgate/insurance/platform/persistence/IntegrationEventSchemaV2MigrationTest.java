package com.northgate.insurance.platform.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.northgate.insurance.support.IsolatedInfrastructure;

/**
 * V23 applied to a database that already holds schema 1 outbox rows: legacy
 * rows stay valid and claimable, pending user.* rows are retired as FAILED
 * with an explicit reason (never deleted), and the new constraints hold.
 */
class IntegrationEventSchemaV2MigrationTest {

    private static final String DATABASE = "migration_v23";

    private static JdbcTemplate jdbc;

    private static final UUID LEGACY_QUOTE_EVENT = UUID.randomUUID();

    private static final UUID PENDING_USER_EVENT = UUID.randomUUID();

    private static final UUID PUBLISHED_USER_EVENT = UUID.randomUUID();

    @BeforeAll
    static void migrateWithExistingRows() {

        var container = IsolatedInfrastructure.postgres();
        try (var connection = java.sql.DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(),
                container.getPassword()); var statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + DATABASE);
            statement.execute("CREATE DATABASE " + DATABASE);
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException(exception);
        }

        String url = container.getJdbcUrl().replace("/" + container.getDatabaseName(), "/" + DATABASE);
        var dataSource = new DriverManagerDataSource(url, container.getUsername(), container.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        flyway(dataSource, "22").migrate();

        insertLegacy(LEGACY_QUOTE_EVENT, "QuoteCreated", "Quote", "quote.quote.created", "PENDING");
        insertLegacy(PENDING_USER_EVENT, "UserCreated", "User", "user.user.created", "PENDING");
        insertLegacy(PUBLISHED_USER_EVENT, "UserCreated", "User", "user.user.created", "PUBLISHED");

        flyway(dataSource, null).migrate();
    }

    @Test
    void legacyRowsRemainValidAndClaimable() {
        Map<String, Object> row = row(LEGACY_QUOTE_EVENT);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("schema_version")).isEqualTo(1);
        assertThat(row.get("version_event_count")).isNull();
    }

    @Test
    void pendingUserEventsAreRetiredWithAnExplicitReasonAndKept() {
        Map<String, Object> retired = row(PENDING_USER_EVENT);
        assertThat(retired.get("status")).isEqualTo("FAILED");
        assertThat((String) retired.get("last_error")).startsWith("RETIRED_ROUTE");
        assertThat(retired.get("next_attempt_at")).isNull();

        assertThat(row(PUBLISHED_USER_EVENT).get("status")).isEqualTo("PUBLISHED");
    }

    @Test
    void countConstraintsAndDeletionProtectionHold() {
        // schema 2 requires a count; schema 1 forbids it; sequence <= count
        assertThatThrownBy(() -> insert(UUID.randomUUID(), 2, null, 1)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insert(UUID.randomUUID(), 1, 1, 1)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insert(UUID.randomUUID(), 2, 1, 2)).isInstanceOf(DataAccessException.class);
        insert(UUID.randomUUID(), 2, 2, 2);

        assertThatThrownBy(() -> jdbc.update("UPDATE write_model.outbox_messages SET version_event_count = 3 "
                + "WHERE schema_version = 2")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM write_model.outbox_messages WHERE event_id = ?",
                PUBLISHED_USER_EVENT)).isInstanceOf(DataAccessException.class);
    }

    private static Flyway flyway(javax.sql.DataSource dataSource, String target) {
        var configuration = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .defaultSchema("public");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private static void insertLegacy(UUID eventId, String type, String aggregateType, String routingKey,
            String status) {
        jdbc.update("""
                INSERT INTO write_model.outbox_messages (event_id, event_type, schema_version, aggregate_type,
                    aggregate_id, aggregate_version, event_sequence, occurred_at, correlation_id, causation_id,
                    routing_key, payload, status, next_attempt_at, published_at)
                VALUES (?, ?, 1, ?, ?, 1, 1, now(), ?, ?, ?, '{}'::jsonb, ?,
                    CASE WHEN ? = 'PENDING' THEN now() END, CASE WHEN ? = 'PUBLISHED' THEN now() END)
                """, eventId, type, aggregateType, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                routingKey, status, status, status);
    }

    private static void insert(UUID eventId, int schema, Integer count, int sequence) {
        jdbc.update("""
                INSERT INTO write_model.outbox_messages (event_id, event_type, schema_version, aggregate_type,
                    aggregate_id, aggregate_version, event_sequence, version_event_count, occurred_at,
                    correlation_id, causation_id, routing_key, payload, status, next_attempt_at)
                VALUES (?, 'PolicyIssued', ?, 'POLICY', ?, 1, ?, ?, now(), ?, ?, 'policy.policy.issued',
                    '{}'::jsonb, 'PENDING', now())
                """, eventId, schema, UUID.randomUUID(), sequence, count, UUID.randomUUID(), UUID.randomUUID());
    }

    private static Map<String, Object> row(UUID eventId) {
        return jdbc.queryForMap("SELECT * FROM write_model.outbox_messages WHERE event_id = ?", eventId);
    }
}
