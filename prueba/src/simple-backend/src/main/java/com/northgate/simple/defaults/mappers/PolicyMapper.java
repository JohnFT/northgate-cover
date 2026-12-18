package com.northgate.simple.defaults.mappers;

import java.time.Instant;
import java.util.UUID;

import com.northgate.simple.defaults.models.Enums.Origin;
import com.northgate.simple.defaults.models.entity.Policy;
import com.northgate.simple.defaults.models.entity.PolicyVersion;
import com.northgate.simple.defaults.models.entity.Quote;
import com.northgate.simple.defaults.rules.ProrationRules;

/** Issued quote → Policy entity and its first version. */
public final class PolicyMapper {

    private PolicyMapper() {
    }

    public static Policy toEntity(Quote quote, String policyNumber, String reason, UUID actor, Instant now) {
        return new Policy(UUID.randomUUID(), policyNumber, quote.id(), quote.businessName(), quote.businessType(),
                quote.currency(), quote.marketId(), quote.marketVersion(), quote.startDate(),
                ProrationRules.termEnd(quote.startDate()), now, actor, reason, Origin.SIMPLE.name());
    }

    public static PolicyVersion firstVersion(Policy policy, Quote quote, String reason, UUID actor, Instant now) {
        return new PolicyVersion(policy.id(), 1, quote.insuredValue(), quote.annualPremium(), quote.startDate(),
                reason, now, actor);
    }
}
