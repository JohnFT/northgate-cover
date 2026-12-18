package com.northgate.insurance.projection.internal.adapter.out.persistence.mappers;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.date;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.instant;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.uuid;

import java.util.Currency;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.QuoteSummaryEntity;
import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;
import com.northgate.insurance.shared.Money;

public final class QuoteSummaryEntityMapper {

    public static final RowMapper<QuoteSummaryEntity> ROW_MAPPER = (rs, rowNum) -> new QuoteSummaryEntity(
            uuid(rs, "quote_id"),
            rs.getString("business_name"),
            rs.getString("business_id_type"), rs.getString("business_id_number"),
            rs.getString("business_type"),
            rs.getBigDecimal("insured_value"),
            rs.getBigDecimal("annual_premium"),
            rs.getString("currency"),
            date(rs, "start_date"),
            instant(rs, "created_at"),
            uuid(rs, "created_by"),
            instant(rs, "expires_at"),
            rs.getString("lifecycle_status"),
            rs.getString("review_status"),
            instant(rs, "reviewed_at"),
            uuid(rs, "reviewed_by"),
            rs.getString("review_reason"),
            rs.getString("market_id"),
            rs.getInt("market_version"),
            uuid(rs, "policy_id"),
            instant(rs, "issued_at"),
            rs.getLong("aggregate_version"),
            uuid(rs, "last_event_id"),
            instant(rs, "projected_at"));

    private QuoteSummaryEntityMapper() {
    }

    public static QuoteSummaryEntity toEntity(QuoteSummary summary) {
        return new QuoteSummaryEntity(
                summary.quoteId(),
                summary.businessName(),
                summary.businessIdType(), summary.businessIdNumber(),
                summary.businessType(),
                summary.insuredValue().amount(),
                summary.annualPremium().amount(),
                summary.annualPremium().currency().getCurrencyCode(),
                summary.startDate(),
                summary.createdAt(),
                summary.createdBy(),
                summary.expiresAt(),
                summary.lifecycleStatus().name(),
                summary.reviewStatus().name(),
                summary.reviewedAt(),
                summary.reviewedBy(),
                summary.reviewReason(),
                summary.marketId(),
                summary.marketVersion(),
                summary.policyId(),
                summary.issuedAt(),
                summary.stamp().aggregateVersion(),
                summary.stamp().lastEventId(),
                summary.stamp().projectedAt());
    }

    public static QuoteSummary toModel(QuoteSummaryEntity entity) {
        Currency currency = Currency.getInstance(entity.currency());

        return new QuoteSummary(
                entity.quoteId(),
                entity.businessName(),
                entity.businessIdType(), entity.businessIdNumber(),
                entity.businessType(),
                new Money(entity.insuredValue(), currency),
                new Money(entity.annualPremium(), currency),
                entity.startDate(),
                entity.createdAt(),
                entity.createdBy(),
                entity.expiresAt(),
                QuoteStatus.valueOf(entity.lifecycleStatus()),
                QuoteReviewStatus.valueOf(entity.reviewStatus()),
                entity.reviewedAt(),
                entity.reviewedBy(),
                entity.reviewReason(),
                entity.marketId(),
                entity.marketVersion(),
                entity.policyId(),
                entity.issuedAt(),
                new VersionStamp(entity.aggregateVersion(), entity.lastEventId(), entity.projectedAt()));
    }
}
