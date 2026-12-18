package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.Quote;
import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.QuoteFilter;
import com.northgate.simple.mapper.QuoteMapper;

@Repository
public class QuoteRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public QuoteRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return false when a quote with this id already exists (sync replays are harmless) */
    public boolean insert(Quote q) {
        var params = new MapSqlParameterSource()
                .addValue("id", q.id()).addValue("businessName", q.businessName())
                .addValue("idType", q.businessIdType()).addValue("idNumber", q.businessIdNumber())
                .addValue("businessType", q.businessType()).addValue("insuredValue", q.insuredValue())
                .addValue("annualPremium", q.annualPremium()).addValue("currency", q.currency())
                .addValue("marketId", q.marketId()).addValue("marketVersion", q.marketVersion())
                .addValue("startDate", q.startDate()).addValue("status", q.status())
                .addValue("reviewStatus", q.reviewStatus()).addValue("reviewedAt", ts(q.reviewedAt()))
                .addValue("reviewedBy", q.reviewedBy()).addValue("reviewReason", q.reviewReason())
                .addValue("reason", q.reason()).addValue("createdAt", ts(q.createdAt()))
                .addValue("createdBy", q.createdBy()).addValue("expiresAt", ts(q.expiresAt()))
                .addValue("policyId", q.policyId()).addValue("origin", q.origin());
        return jdbc.update("""
                INSERT INTO quotes (id, business_name, business_id_type, business_id_number, business_type,
                    insured_value, annual_premium, currency, market_id, market_version, start_date, status,
                    review_status, reviewed_at, reviewed_by, review_reason, reason, created_at, created_by,
                    expires_at, policy_id, origin)
                VALUES (:id, :businessName, :idType, :idNumber, :businessType, :insuredValue, :annualPremium,
                    :currency, :marketId, :marketVersion, :startDate, :status, :reviewStatus, :reviewedAt,
                    :reviewedBy, :reviewReason, :reason, :createdAt, :createdBy, :expiresAt, :policyId, :origin)
                ON CONFLICT (id) DO NOTHING
                """, params) == 1;
    }

    public Optional<Quote> findById(UUID id) {
        return jdbc.query("SELECT * FROM quotes WHERE id = :id", new MapSqlParameterSource("id", id),
                QuoteMapper.ROW).stream().findFirst();
    }

    public PageResult<Quote> search(QuoteFilter filter, int page, int size, Instant now) {
        var params = new MapSqlParameterSource().addValue("now", ts(now));
        var where = new StringBuilder(" WHERE 1 = 1");
        if (filter.status() != null) {
            switch (filter.status()) {
                case "OPEN" -> where.append(" AND status = 'OPEN' AND expires_at > :now");
                case "EXPIRED" -> where.append(" AND status = 'OPEN' AND expires_at <= :now");
                default -> where.append(" AND status = :status");
            }
            params.addValue("status", filter.status());
        }
        if (filter.reviewStatuses() != null && !filter.reviewStatuses().isEmpty()) {
            where.append(" AND review_status IN (:reviewStatuses)");
            params.addValue("reviewStatuses", filter.reviewStatuses());
        }
        if (filter.businessType() != null) {
            where.append(" AND business_type = :businessType");
            params.addValue("businessType", filter.businessType());
        }
        if (filter.businessName() != null) {
            where.append(" AND business_name ILIKE :businessName");
            params.addValue("businessName", filter.businessName().replace("%", "\\%") + "%");
        }
        long total = jdbc.queryForObject("SELECT count(*) FROM quotes" + where, params, Long.class);
        String order = filter.reviewHistory() ? " ORDER BY reviewed_at DESC, id DESC" : " ORDER BY created_at DESC, id DESC";
        params.addValue("limit", size).addValue("offset", page * size);
        var content = jdbc.query("SELECT * FROM quotes" + where + order + " LIMIT :limit OFFSET :offset", params,
                QuoteMapper.ROW);
        return PageResult.of(content, page, size, total);
    }

    public void updateReview(UUID id, String reviewStatus, Instant at, UUID by, String reason) {
        jdbc.update("""
                UPDATE quotes SET review_status = :reviewStatus, reviewed_at = :at, reviewed_by = :by,
                    review_reason = :reason
                WHERE id = :id
                """, new MapSqlParameterSource().addValue("id", id).addValue("reviewStatus", reviewStatus)
                .addValue("at", ts(at)).addValue("by", by).addValue("reason", reason));
    }

    public void markIssued(UUID id, UUID policyId) {
        jdbc.update("UPDATE quotes SET status = 'ISSUED', policy_id = :policyId WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("policyId", policyId));
    }
    /** Bumps the aggregate version and returns it. */
    public long nextVersion(UUID id) {
        return jdbc.queryForObject("UPDATE quotes SET version = version + 1 WHERE id = :id RETURNING version",
                new MapSqlParameterSource("id", id), Long.class);
    }

    /** Imported events carry the version of the main backend. */
    public void setVersion(UUID id, long version) {
        jdbc.update("UPDATE quotes SET version = GREATEST(version, :version) WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("version", version));
    }
}
