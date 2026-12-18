package com.northgate.simple.defaults.marshallers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.northgate.simple.defaults.models.entity.Cancellation;
import com.northgate.simple.defaults.models.entity.Policy;
import com.northgate.simple.defaults.models.entity.PolicyVersion;
import com.northgate.simple.defaults.models.PolicyRow;
import com.northgate.simple.defaults.beans.response.CancellationResponse;
import com.northgate.simple.defaults.beans.response.MoneyResponse;
import com.northgate.simple.defaults.beans.response.PolicyDetailResponse;
import com.northgate.simple.defaults.beans.response.PolicyResponse;
import com.northgate.simple.defaults.beans.response.PolicyVersionResponse;

/** Policy entities → endpoint responses. */
public final class PolicyMarshaller {

    private PolicyMarshaller() {
    }

    public static PolicyResponse toResponse(PolicyRow row, Map<UUID, String> names) {
        Policy p = row.policy();
        return new PolicyResponse(p.id(), p.policyNumber(), p.quoteId(), p.businessName(), p.businessType(),
                row.status(), p.startDate(), p.endDate(), money(row.insuredValue(), p.currency()),
                money(row.annualPremium(), p.currency()), row.scheduledCancellationDate(), p.issuedAt(),
                names.get(p.issuedBy()), p.marketId(), p.marketVersion(), p.origin());
    }

    public static PolicyDetailResponse toDetail(PolicyRow row, List<PolicyVersion> versions, Cancellation latest,
            String cancellationStatus, Map<UUID, String> names) {
        String currency = row.policy().currency();
        var versionResponses = versions.stream()
                .map(v -> new PolicyVersionResponse(v.versionNumber(), money(v.insuredValue(), currency),
                        money(v.annualPremium(), currency), v.effectiveDate(), v.reason(), v.createdAt()))
                .toList();
        var cancellation = latest == null ? null
                : new CancellationResponse(latest.id(), latest.effectiveDate(), cancellationStatus, latest.reason(),
                        latest.requestedAt(), latest.withdrawnAt(), latest.withdrawalReason());
        return new PolicyDetailResponse(toResponse(row, names), versionResponses, cancellation);
    }

    private static MoneyResponse money(java.math.BigDecimal amount, String currency) {
        return amount == null ? null : new MoneyResponse(amount, currency);
    }
}
