package com.northgate.insurance.projection.internal.adapter.out.persistence;

import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.projection.internal.application.ports.ReadModelMaintenanceInterface;

/**
 * Rebuild support. One TRUNCATE statement empties every table together (it
 * is transactional in PostgreSQL and bypasses the row-level immutability
 * triggers by design). It takes ACCESS EXCLUSIVE locks: stop the projection
 * consumers first.
 */
public class ReadModelMaintenanceAdapter implements ReadModelMaintenanceInterface {

    private static final String TRUNCATE_ALL = """
            TRUNCATE TABLE
                read_model.premium_movement_view,
                read_model.policy_version_view,
                read_model.policy_details,
                read_model.policy_summary,
                read_model.quote_summary,
                read_model.processed_events,
                read_model.projection_staged_events,
                read_model.projection_checkpoints
            """;

    private final JdbcTemplate jdbcTemplate;

    public ReadModelMaintenanceAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    @Override
    public void truncateAll() {
        jdbcTemplate.execute(TRUNCATE_ALL);
    }
}
