package com.northgate.simple.policy.base.task;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;
import com.northgate.simple.policy.base.interfaces.SimulateEndorsementTaskInterface;
import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.policy.common.service.ProrationService;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.PremiumCalculationService;
import com.northgate.simple.shared.constants.Enums.BusinessType;
import com.northgate.simple.shared.exception.ApiException;

/**
 * New premium with the policy's own market version, and the prorated
 * difference against the version in force on the effective date.
 * Simplification: no reconciliation of later versions (no ADJUSTMENT movements).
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
    @Transactional(readOnly = true)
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
        var inForce = loaded.versionAt(effectiveDate);
        var proposed = PremiumCalculationService.price(market, type, insuredValue);
        if (inForce.insuredValue().compareTo(proposed.insuredValue()) == 0) {
            throw ApiException.invalid("INSURED_VALUE_UNCHANGED",
                    "The new insured value must differ from the existing insured value");
        }
        var current = PremiumCalculationService.price(market, type, inForce.insuredValue());
        var difference = proposed.annualPremium().subtract(inForce.annualPremium());
        long termDays = loaded.termDays();
        long remainingDays = loaded.remainingDays(effectiveDate);
        return new EndorsementSimulationResponse(policyId, inForce.insuredValue(), proposed.insuredValue(),
                inForce.annualPremium(), proposed.annualPremium(), effectiveDate, policy.startDate(), policy.endDate(),
                termDays, remainingDays, ProrationService.prorate(difference, remainingDays, termDays),
                policy.currency(), policy.businessType(), market.rateFor(type), market.minimumPremium(),
                market.riskLoadingThreshold(), market.riskLoadingFactor(), PolicyMarshaller.toBreakdown(current),
                PolicyMarshaller.toBreakdown(proposed), difference);
    }
}
