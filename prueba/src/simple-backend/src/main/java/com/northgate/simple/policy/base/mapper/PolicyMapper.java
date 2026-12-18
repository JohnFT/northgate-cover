package com.northgate.simple.policy.base.mapper;

import com.northgate.simple.shared.constants.Enums.Origin;

import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.service.ProrationService;
import com.northgate.simple.quotation.common.entity.Quote;

import java.time.Instant;
import java.util.UUID;

/** Issued quote → Policy entity and its first version. */
public final class PolicyMapper {

    private PolicyMapper() {
    }

    public static Policy toEntity(Quote quote, String policyNumber, String reason, UUID actor, Instant now) {
        return new Policy(UUID.randomUUID(), policyNumber, quote.id(), quote.businessName(), quote.businessType(),
                quote.currency(), quote.marketId(), quote.marketVersion(), quote.startDate(),
                ProrationService.termEnd(quote.startDate()), now, actor, reason, Origin.SIMPLE.name());
    }

    public static PolicyVersion firstVersion(Policy policy, Quote quote, String reason, UUID actor, Instant now) {
        return new PolicyVersion(policy.id(), 1, quote.insuredValue(), quote.annualPremium(), quote.startDate(),
                reason, now, actor);
    }
}
