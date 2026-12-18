package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.PolicyFilter;
import com.northgate.simple.bean.model.PolicyRow;
import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.mapper.PolicyMapper;

@Repository
public class PolicyRepository {

    /**
     * Status and version in force on :today. The CASE mirrors PolicyStatusRules so
     * the list can be filtered by status in SQL.
     */
    private static final String LISTED = """
            SELECT p.*, c.effective_date AS cancellation_date,
                   v.insured_value AS current_insured_value, v.annual_premium AS current_annual_premium,
                   CASE
                       WHEN :today < p.start_date THEN 'PENDING'
                       WHEN c.effective_date IS NOT NULL AND :today >= c.effective_date THEN 'CANCELLED'
                       WHEN :today > p.end_date THEN 'EXPIRED'
                       WHEN c.effective_date IS NOT NULL THEN 'CANCELLATION_SCHEDULED'
                       ELSE 'ACTIVE'
                   END AS status
            FROM policies p
            LEFT JOIN LATERAL (
                SELECT effective_date FROM cancellations
                WHERE policy_id = p.id AND withdrawn_at IS NULL
                ORDER BY requested_at DESC LIMIT 1) c ON TRUE
            LEFT JOIN LATERAL (
                SELECT insured_value, annual_premium FROM policy_versions
                WHERE policy_id = p.id
                ORDER BY (effective_date <= :today) DESC, version_number DESC LIMIT 1) v ON TRUE
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final String numberSequence;

    public PolicyRepository(NamedParameterJdbcTemplate jdbc, SimpleProperties properties) {
        this.jdbc = jdbc;
        this.numberSequence = properties.policyNumberSequence();
    }

    /** POL-YYYY-NNNNNN from the configured sequence (shared with the current backend). */
    public String nextPolicyNumber(int year) {
        Long next = jdbc.getJdbcTemplate().queryForObject("SELECT nextval('" + numberSequence + "')", Long.class);
        return "POL-%04d-%06d".formatted(year, next);
    }

    /** @return false when a policy with this id already exists */
    public boolean insert(Policy p) {
        return jdbc.update("""
                INSERT INTO policies (id, policy_number, quote_id, business_name, business_type, currency,
                    market_id, market_version, start_date, end_date, issued_at, issued_by, issue_reason, origin)
                VALUES (:id, :number, :quoteId, :businessName, :businessType, :currency, :marketId,
                    :marketVersion, :startDate, :endDate, :issuedAt, :issuedBy, :issueReason, :origin)
                ON CONFLICT (id) DO NOTHING
                """, new MapSqlParameterSource().addValue("id", p.id()).addValue("number", p.policyNumber())
                .addValue("quoteId", p.quoteId()).addValue("businessName", p.businessName())
                .addValue("businessType", p.businessType()).addValue("currency", p.currency())
                .addValue("marketId", p.marketId()).addValue("marketVersion", p.marketVersion())
                .addValue("startDate", p.startDate()).addValue("endDate", p.endDate())
                .addValue("issuedAt", ts(p.issuedAt())).addValue("issuedBy", p.issuedBy())
                .addValue("issueReason", p.issueReason()).addValue("origin", p.origin())) == 1;
    }

    public Optional<Policy> findById(UUID id) {
        return jdbc.query("SELECT * FROM policies WHERE id = :id", new MapSqlParameterSource("id", id),
                PolicyMapper.ROW).stream().findFirst();
    }

    public Optional<PolicyRow> findListed(UUID id, LocalDate today) {
        return jdbc.query("SELECT * FROM (" + LISTED + ") x WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("today", today), PolicyMapper.LISTED)
                .stream().findFirst();
    }

    public PageResult<PolicyRow> search(PolicyFilter filter, int page, int size, LocalDate today) {
        var params = new MapSqlParameterSource().addValue("today", today);
        var where = new StringBuilder(" WHERE 1 = 1");
        if (filter.status() != null) {
            where.append(" AND status = :status");
            params.addValue("status", filter.status());
        }
        if (filter.policyNumber() != null) {
            where.append(" AND policy_number = :policyNumber");
            params.addValue("policyNumber", filter.policyNumber());
        }
        if (filter.businessName() != null) {
            where.append(" AND business_name ILIKE :businessName");
            params.addValue("businessName", filter.businessName().replace("%", "\\%") + "%");
        }
        String from = " FROM (" + LISTED + ") x" + where;
        long total = jdbc.queryForObject("SELECT count(*)" + from, params, Long.class);
        params.addValue("limit", size).addValue("offset", page * size);
        var content = jdbc.query("SELECT *" + from + " ORDER BY issued_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, PolicyMapper.LISTED);
        return PageResult.of(content, page, size, total);
    }
    /** Bumps the aggregate version and returns it. */
    public long nextVersion(UUID id) {
        return jdbc.queryForObject("UPDATE policies SET version = version + 1 WHERE id = :id RETURNING version",
                new MapSqlParameterSource("id", id), Long.class);
    }

    /** Imported events carry the version of the main backend. */
    public void setVersion(UUID id, long version) {
        jdbc.update("UPDATE policies SET version = GREATEST(version, :version) WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("version", version));
    }
}
