package com.northgate.simple.policy.base.task;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;
import com.northgate.simple.policy.base.interfaces.SimulateEndorsementTaskInterface;
import com.northgate.simple.policy.common.service.ProrationService;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.PremiumCalculationService;
import com.northgate.simple.shared.exception.ApiException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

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
        var current = PremiumCalculationService.price(market, type, loaded.versionAt(effectiveDate).insuredValue());
        var proposed = PremiumCalculationService.price(market, type, insuredValue);
        var difference = proposed.annualPremium().subtract(current.annualPremium());
        long termDays = loaded.termDays();
        long remainingDays = loaded.remainingDays(effectiveDate);
        return new EndorsementSimulationResponse(policyId, policy.currency(), effectiveDate, policy.startDate(),
                policy.endDate(), termDays, remainingDays, current, proposed, difference,
                ProrationService.prorate(difference, remainingDays, termDays));
    }
}
