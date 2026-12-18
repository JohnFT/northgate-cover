package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.SimulateCancellationTaskInterface;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.beans.response.CancellationSimulationResponse;
import com.northgate.simple.defaults.rules.ProrationRules;

/** Refund of a cancellation: annual premium in force × R / D. Nothing is stored. */
@Component
public class SimulateCancellationTask implements SimulateCancellationTaskInterface {

    private final PolicyContext context;
    private final Clock clock;

    public SimulateCancellationTask(PolicyContext context, Clock clock) {
        this.context = context;
        this.clock = clock;
    }

    @Override
    public CancellationSimulationResponse execute(UUID policyId, LocalDate effectiveDate) {
        var loaded = context.load(policyId, LocalDate.now(clock));
        loaded.requireChangeable(effectiveDate, "Cancellation");
        var policy = loaded.policy();
        var annualPremium = loaded.versionAt(effectiveDate).annualPremium();
        long termDays = loaded.termDays();
        long remainingDays = loaded.remainingDays(effectiveDate);
        return new CancellationSimulationResponse(policyId, policy.currency(), effectiveDate, policy.startDate(),
                policy.endDate(), termDays, remainingDays, annualPremium,
                ProrationRules.prorate(annualPremium, remainingDays, termDays));
    }
}
