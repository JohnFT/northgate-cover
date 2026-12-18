package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.SimulateEndorsementTaskInterface;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.Enums.BusinessType;
import com.northgate.simple.defaults.beans.response.EndorsementSimulationResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.rules.MarketCatalog;
import com.northgate.simple.defaults.rules.ProrationRules;
import com.northgate.simple.defaults.rules.RatingRules;

/**
 * Prices a new insured value with the policy's own market version and prorates
 * the annual difference: (new − current) × R / D. Nothing is stored.
 */
@Component
public class SimulateEndorsementTask implements SimulateEndorsementTaskInterface {

    private final PolicyContext context;
    private final MarketCatalog markets;
    private final Clock clock;

    public SimulateEndorsementTask(PolicyContext context, MarketCatalog markets, Clock clock) {
        this.context = context;
        this.markets = markets;
        this.clock = clock;
    }

    @Override
    public EndorsementSimulationResponse execute(UUID policyId, BigDecimal insuredValue, LocalDate effectiveDate) {
        var loaded = context.load(policyId, LocalDate.now(clock));
        loaded.requireChangeable(effectiveDate, "Endorsement");
        if (effectiveDate.isBefore(loaded.latestVersion().effectiveDate())) {
            throw ApiException.invalid("INVALID_EFFECTIVE_DATE",
                    "Endorsement cannot take effect before the latest version");
        }
        var policy = loaded.policy();
        var market = markets.byId(policy.marketId(), policy.marketVersion());
        var type = BusinessType.valueOf(policy.businessType());
        var current = RatingRules.price(market, type, loaded.versionAt(effectiveDate).insuredValue());
        var proposed = RatingRules.price(market, type, insuredValue);
        var difference = proposed.annualPremium().subtract(current.annualPremium());
        long termDays = loaded.termDays();
        long remainingDays = loaded.remainingDays(effectiveDate);
        return new EndorsementSimulationResponse(policyId, policy.currency(), effectiveDate, policy.startDate(),
                policy.endDate(), termDays, remainingDays, current, proposed, difference,
                ProrationRules.prorate(difference, remainingDays, termDays));
    }
}
