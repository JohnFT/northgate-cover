package com.northgate.simple.policy.base.marshaller;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;
import com.northgate.simple.policy.base.dto.response.PolicyCancellationResponse;
import com.northgate.simple.policy.base.dto.response.PolicyDetailsResponse;
import com.northgate.simple.policy.base.dto.response.PolicySummaryResponse;
import com.northgate.simple.policy.base.dto.response.PolicyVersionResponse;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.model.PolicyRow;
import com.northgate.simple.policy.common.service.PolicyStatusService;
import com.northgate.simple.rating.common.model.PremiumBreakdown;
import com.northgate.simple.shared.dto.MoneyResponse;

/** Policy entities → endpoint responses. */
public final class PolicyMarshaller {

    private PolicyMarshaller() {
    }

    /** {@code projectedAt}: there is no separate read model, so the time of the answer. */
    public static PolicySummaryResponse toSummary(PolicyRow row, LocalDate asOf, Instant projectedAt) {
        Policy p = row.policy();
        return new PolicySummaryResponse(p.id(), p.policyNumber(), p.quoteId(), p.businessName(), p.businessType(),
                p.startDate(), p.endDate(), p.currency(), row.status(), row.scheduledCancellationDate(),
                row.latestVersionNumber() == null ? 1 : row.latestVersionNumber(),
                row.currentVersionNumber() == null ? null : row.currentVersionNumber().longValue(),
                money(row.insuredValue(), p.currency()), money(row.annualPremium(), p.currency()),
                money(row.netPremium() == null ? BigDecimal.ZERO : row.netPremium(), p.currency()), p.issuedAt(),
                p.version(), projectedAt, asOf);
    }

    public static PolicyDetailsResponse toDetails(PolicyRow row, List<PolicyVersion> versions, Cancellation latest,
            LocalDate asOf, Instant projectedAt) {
        Policy p = row.policy();
        var cancellation = latest == null ? null
                : new PolicyCancellationResponse(latest.id(), PolicyStatusService.cancellationStatus(latest, asOf),
                        latest.effectiveDate(), latest.requestedAt(), latest.requestedBy(), latest.reason(),
                        latest.withdrawnAt(), latest.withdrawnBy(), latest.withdrawalReason());
        return new PolicyDetailsResponse(toSummary(row, asOf, projectedAt), p.marketId(), p.marketVersion(),
                p.issuedBy(), p.issueReason(), cancellation,
                versions.stream().map(v -> toVersion(v, p.currency(), versions)).toList());
    }

    public static PolicyVersionResponse toVersion(PolicyVersion v, String currency, List<PolicyVersion> versions) {
        return new PolicyVersionResponse(v.versionNumber(),
                versions.stream().filter(old -> old.withdrawnAt() == null && old.versionNumber() < v.versionNumber()).mapToLong(PolicyVersion::versionNumber).max().stream().boxed().findFirst().orElse(null), v.aggregateVersion(),
                money(v.insuredValue(), currency), money(v.annualPremium(), currency), v.effectiveDate(), v.reason(),
                v.createdAt(), v.createdBy(), v.withdrawnAt(), v.withdrawnBy(), v.withdrawalReason());
    }

    public static EndorsementSimulationResponse.Breakdown toBreakdown(PremiumBreakdown p) {
        return new EndorsementSimulationResponse.Breakdown(p.insuredValue(), p.basePremium(), p.riskLoading(),
                p.riskLoadingApplied(), p.minimumPremiumAdjustment(), p.annualPremium());
    }

    private static MoneyResponse money(BigDecimal amount, String currency) {
        return amount == null ? null : new MoneyResponse(amount, currency);
    }
}
