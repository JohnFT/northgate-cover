package com.northgate.simple.mapper;

import static com.northgate.simple.mapper.Rows.date;
import static com.northgate.simple.mapper.Rows.instant;
import static com.northgate.simple.mapper.Rows.uuid;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.simple.bean.entity.Quote;
import com.northgate.simple.bean.model.Enums.QuoteStatus;
import com.northgate.simple.bean.model.Enums.ReviewStatus;
import com.northgate.simple.bean.response.MoneyResponse;
import com.northgate.simple.bean.response.QuoteResponse;

/** quotes row ↔ Quote ↔ QuoteResponse. */
public final class QuoteMapper {

    public static final RowMapper<Quote> ROW = (rs, n) -> new Quote(
            uuid(rs, "id"), rs.getString("business_name"), rs.getString("business_id_type"),
            rs.getString("business_id_number"), rs.getString("business_type"), rs.getBigDecimal("insured_value"),
            rs.getBigDecimal("annual_premium"), rs.getString("currency"), rs.getString("market_id"),
            rs.getInt("market_version"), date(rs, "start_date"), rs.getString("status"),
            rs.getString("review_status"), instant(rs, "reviewed_at"), uuid(rs, "reviewed_by"),
            rs.getString("review_reason"), rs.getString("reason"), instant(rs, "created_at"),
            uuid(rs, "created_by"), instant(rs, "expires_at"), uuid(rs, "policy_id"), rs.getString("origin"));

    private QuoteMapper() {
    }

    /** OPEN quotes past their validity are reported as EXPIRED. */
    public static String status(Quote quote, Instant now) {
        boolean expired = QuoteStatus.OPEN.name().equals(quote.status()) && !now.isBefore(quote.expiresAt());
        return expired ? QuoteStatus.EXPIRED.name() : quote.status();
    }

    public static QuoteResponse toResponse(Quote q, Map<UUID, String> names, Instant now) {
        return new QuoteResponse(q.id(), q.businessName(), q.businessIdType(), q.businessIdNumber(),
                q.businessType(), new MoneyResponse(q.insuredValue(), q.currency()),
                new MoneyResponse(q.annualPremium(), q.currency()), q.startDate(), status(q, now),
                q.reviewStatus(), !ReviewStatus.NOT_REQUIRED.name().equals(q.reviewStatus()), q.reason(),
                q.createdAt(), names.get(q.createdBy()), q.expiresAt(), q.reviewedAt(), names.get(q.reviewedBy()),
                q.reviewReason(), q.marketId(), q.marketVersion(), q.policyId(), q.origin());
    }
}
