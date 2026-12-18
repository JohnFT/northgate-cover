package com.northgate.insurance.projection.internal.adapter.out.persistence.mappers;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.date;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.instant;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.nullableLong;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.uuid;

import java.util.Currency;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicyDetailsEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicySummaryEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PremiumMovementEntity;
import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellation;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetails;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementType;
import com.northgate.insurance.shared.Money;

public final class PolicyEntityMapper {

    public static final RowMapper<PolicySummaryEntity> SUMMARY_ROW_MAPPER = (rs, rowNum) -> new PolicySummaryEntity(
            uuid(rs, "policy_id"),
            rs.getString("policy_number"),
            uuid(rs, "quote_id"),
            rs.getString("business_name"),
            rs.getString("business_type"),
            date(rs, "start_date"),
            date(rs, "end_date"),
            rs.getString("currency"),
            rs.getLong("latest_version_number"),
            rs.getBigDecimal("net_premium"),
            date(rs, "cancellation_effective_date"),
            instant(rs, "issued_at"),
            rs.getLong("aggregate_version"),
            uuid(rs, "last_event_id"),
            instant(rs, "projected_at"));

    public static final RowMapper<PolicyDetailsEntity> DETAILS_ROW_MAPPER = (rs, rowNum) -> new PolicyDetailsEntity(
            uuid(rs, "policy_id"),
            rs.getString("market_id"),
            rs.getInt("market_version"),
            uuid(rs, "issued_by"),
            rs.getString("issue_reason"),
            uuid(rs, "cancellation_id"),
            rs.getString("cancellation_status"),
            date(rs, "cancellation_effective_date"),
            instant(rs, "cancellation_requested_at"),
            uuid(rs, "cancellation_requested_by"),
            rs.getString("cancellation_reason"),
            instant(rs, "cancellation_withdrawn_at"),
            uuid(rs, "cancellation_withdrawn_by"),
            rs.getString("cancellation_withdrawal_reason"),
            rs.getLong("aggregate_version"),
            instant(rs, "projected_at"));

    public static final RowMapper<PolicyVersionEntity> VERSION_ROW_MAPPER = (rs, rowNum) -> new PolicyVersionEntity(
            uuid(rs, "policy_id"),
            rs.getLong("version_number"),
            nullableLong(rs, "previous_version_number"),
            rs.getBigDecimal("insured_value"),
            rs.getBigDecimal("annual_premium"),
            rs.getString("currency"),
            date(rs, "effective_date"),
            instant(rs, "created_at"),
            uuid(rs, "created_by"),
            rs.getString("reason"),
            rs.getLong("aggregate_version"),
            uuid(rs, "event_id"),
            instant(rs, "projected_at"), instant(rs, "withdrawn_at"), uuid(rs, "withdrawn_by"), rs.getString("withdrawal_reason"));

    public static final RowMapper<PremiumMovementEntity> MOVEMENT_ROW_MAPPER = (rs, rowNum) -> new PremiumMovementEntity(
            uuid(rs, "movement_id"),
            uuid(rs, "policy_id"),
            rs.getString("movement_type"),
            rs.getBigDecimal("amount"),
            rs.getString("currency"),
            date(rs, "effective_date"),
            instant(rs, "created_at"),
            uuid(rs, "performed_by"),
            rs.getString("reason"),
            nullableLong(rs, "policy_version_number"),
            uuid(rs, "cancellation_id"),
            uuid(rs, "related_movement_id"),
            rs.getLong("aggregate_version"),
            uuid(rs, "event_id"),
            instant(rs, "projected_at"));

    private PolicyEntityMapper() {
    }

    public static PolicySummaryEntity toEntity(PolicySummary summary) {
        return new PolicySummaryEntity(
                summary.policyId(),
                summary.policyNumber(),
                summary.quoteId(),
                summary.businessName(),
                summary.businessType(),
                summary.startDate(),
                summary.endDate(),
                summary.currency().getCurrencyCode(),
                summary.latestVersionNumber(),
                summary.netPremium().amount(),
                summary.cancellationEffectiveDate(),
                summary.issuedAt(),
                summary.stamp().aggregateVersion(),
                summary.stamp().lastEventId(),
                summary.stamp().projectedAt());
    }

    public static PolicySummary toModel(PolicySummaryEntity entity) {
        Currency currency = Currency.getInstance(entity.currency());

        return new PolicySummary(
                entity.policyId(),
                entity.policyNumber(),
                entity.quoteId(),
                entity.businessName(),
                entity.businessType(),
                entity.startDate(),
                entity.endDate(),
                currency,
                entity.latestVersionNumber(),
                new Money(entity.netPremium(), currency),
                entity.cancellationEffectiveDate(),
                entity.issuedAt(),
                new VersionStamp(entity.aggregateVersion(), entity.lastEventId(), entity.projectedAt()));
    }

    public static PolicyDetails toModel(PolicyDetailsEntity entity) {
        PolicyCancellation cancellation = entity.cancellationId() == null
                ? null
                : new PolicyCancellation(
                        entity.cancellationId(),
                        PolicyCancellationStatus.valueOf(entity.cancellationStatus()),
                        entity.cancellationEffectiveDate(),
                        entity.cancellationRequestedAt(),
                        entity.cancellationRequestedBy(),
                        entity.cancellationReason(),
                        entity.cancellationWithdrawnAt(),
                        entity.cancellationWithdrawnBy(),
                        entity.cancellationWithdrawalReason());

        return new PolicyDetails(
                entity.policyId(),
                entity.marketId(),
                entity.marketVersion(),
                entity.issuedBy(),
                entity.issueReason(),
                cancellation,
                entity.aggregateVersion(),
                entity.projectedAt());
    }

    public static PolicyDetailsEntity toEntity(PolicyDetails details) {
        PolicyCancellation cancellation = details.latestCancellation();

        return new PolicyDetailsEntity(
                details.policyId(),
                details.marketId(),
                details.marketVersion(),
                details.issuedBy(),
                details.issueReason(),
                cancellation == null ? null : cancellation.cancellationId(),
                cancellation == null ? null : cancellation.storedStatus().name(),
                cancellation == null ? null : cancellation.effectiveDate(),
                cancellation == null ? null : cancellation.requestedAt(),
                cancellation == null ? null : cancellation.requestedBy(),
                cancellation == null ? null : cancellation.reason(),
                cancellation == null ? null : cancellation.withdrawnAt(),
                cancellation == null ? null : cancellation.withdrawnBy(),
                cancellation == null ? null : cancellation.withdrawalReason(),
                details.aggregateVersion(),
                details.projectedAt());
    }

    public static PolicyVersionEntity toEntity(PolicyVersionRecord version) {
        return new PolicyVersionEntity(
                version.policyId(),
                version.versionNumber(),
                version.previousVersionNumber(),
                version.insuredValue().amount(),
                version.annualPremium().amount(),
                version.annualPremium().currency().getCurrencyCode(),
                version.effectiveDate(),
                version.createdAt(),
                version.createdBy(),
                version.reason(),
                version.aggregateVersion(),
                version.eventId(),
                version.projectedAt());
    }

    public static PolicyVersionRecord toModel(PolicyVersionEntity entity) {
        Currency currency = Currency.getInstance(entity.currency());

        return new PolicyVersionRecord(
                entity.policyId(),
                entity.versionNumber(),
                entity.previousVersionNumber(),
                new Money(entity.insuredValue(), currency),
                new Money(entity.annualPremium(), currency),
                entity.effectiveDate(),
                entity.createdAt(),
                entity.createdBy(),
                entity.reason(),
                entity.aggregateVersion(),
                entity.eventId(),
                entity.projectedAt(), entity.withdrawnAt(), entity.withdrawnBy(), entity.withdrawalReason());
    }

    public static PremiumMovementEntity toEntity(PremiumMovementRecord movement) {
        return new PremiumMovementEntity(
                movement.movementId(),
                movement.policyId(),
                movement.type().name(),
                movement.amount().amount(),
                movement.amount().currency().getCurrencyCode(),
                movement.effectiveDate(),
                movement.createdAt(),
                movement.performedBy(),
                movement.reason(),
                movement.policyVersionNumber(),
                movement.cancellationId(),
                movement.relatedMovementId(),
                movement.aggregateVersion(),
                movement.eventId(),
                movement.projectedAt());
    }

    public static PremiumMovementRecord toModel(PremiumMovementEntity entity) {
        return new PremiumMovementRecord(
                entity.movementId(),
                entity.policyId(),
                PremiumMovementType.valueOf(entity.movementType()),
                new Money(entity.amount(), Currency.getInstance(entity.currency())),
                entity.effectiveDate(),
                entity.createdAt(),
                entity.performedBy(),
                entity.reason(),
                entity.policyVersionNumber(),
                entity.cancellationId(),
                entity.relatedMovementId(),
                entity.aggregateVersion(),
                entity.eventId(),
                entity.projectedAt());
    }
}
