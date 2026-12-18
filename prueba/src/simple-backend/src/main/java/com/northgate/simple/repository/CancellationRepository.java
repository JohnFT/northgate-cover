package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.Cancellation;
import com.northgate.simple.mapper.PolicyMapper;

@Repository
public class CancellationRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CancellationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insert(Cancellation c) {
        return jdbc.update("""
                INSERT INTO cancellations (id, policy_id, effective_date, reason, requested_at, requested_by)
                VALUES (:id, :policyId, :effectiveDate, :reason, :requestedAt, :requestedBy)
                ON CONFLICT (id) DO NOTHING
                """, new MapSqlParameterSource().addValue("id", c.id()).addValue("policyId", c.policyId())
                .addValue("effectiveDate", c.effectiveDate()).addValue("reason", c.reason())
                .addValue("requestedAt", ts(c.requestedAt())).addValue("requestedBy", c.requestedBy())) == 1;
    }

    /** The latest cancellation of the policy, withdrawn or not. */
    public Optional<Cancellation> findLatest(UUID policyId) {
        return jdbc.query("SELECT * FROM cancellations WHERE policy_id = :id ORDER BY requested_at DESC LIMIT 1",
                new MapSqlParameterSource("id", policyId), PolicyMapper.CANCELLATION).stream().findFirst();
    }

    /** The cancellation still in place (not withdrawn), if any. */
    public Optional<Cancellation> findOpen(UUID policyId) {
        return findLatest(policyId).filter(c -> !c.withdrawn());
    }

    public void markWithdrawn(UUID id, Instant at, UUID by, String reason) {
        jdbc.update("""
                UPDATE cancellations SET withdrawn_at = :at, withdrawn_by = :by, withdrawal_reason = :reason
                WHERE id = :id AND withdrawn_at IS NULL
                """, new MapSqlParameterSource().addValue("id", id).addValue("at", ts(at)).addValue("by", by)
                .addValue("reason", reason));
    }
}
