package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.mapper.MovementMapper;

/** Premium ledger: insert and read only. Corrections are new, compensating movements. */
@Repository
public class MovementRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MovementRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insert(Movement m) {
        return jdbc.update("""
                INSERT INTO premium_movements (id, policy_id, type, amount, currency, effective_date,
                    policy_version_number, cancellation_id, related_movement_id, reason, created_at, created_by)
                VALUES (:id, :policyId, :type, :amount, :currency, :effectiveDate, :version, :cancellationId,
                    :relatedId, :reason, :createdAt, :createdBy)
                ON CONFLICT (id) DO NOTHING
                """, new MapSqlParameterSource().addValue("id", m.id()).addValue("policyId", m.policyId())
                .addValue("type", m.type()).addValue("amount", m.amount()).addValue("currency", m.currency())
                .addValue("effectiveDate", m.effectiveDate()).addValue("version", m.policyVersionNumber())
                .addValue("cancellationId", m.cancellationId()).addValue("relatedId", m.relatedMovementId())
                .addValue("reason", m.reason()).addValue("createdAt", ts(m.createdAt()))
                .addValue("createdBy", m.createdBy())) == 1;
    }

    public PageResult<Movement> findByPolicy(UUID policyId, int page, int size) {
        var params = new MapSqlParameterSource("id", policyId);
        long total = jdbc.queryForObject("SELECT count(*) FROM premium_movements WHERE policy_id = :id", params,
                Long.class);
        params.addValue("limit", size).addValue("offset", page * size);
        var content = jdbc.query("""
                SELECT * FROM premium_movements WHERE policy_id = :id
                ORDER BY created_at, id LIMIT :limit OFFSET :offset
                """, params, MovementMapper.ROW);
        return PageResult.of(content, page, size, total);
    }

    public Optional<Movement> findCancellationMovement(UUID cancellationId) {
        return jdbc.query("""
                SELECT * FROM premium_movements WHERE cancellation_id = :id AND type = 'CANCELLATION'
                """, new MapSqlParameterSource("id", cancellationId), MovementMapper.ROW).stream().findFirst();
    }
}
