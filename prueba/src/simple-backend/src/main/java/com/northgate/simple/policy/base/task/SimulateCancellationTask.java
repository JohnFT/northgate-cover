package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.policy.base.dto.response.CancellationSimulationResponse;
import com.northgate.simple.policy.base.interfaces.SimulateCancellationTaskInterface;
import com.northgate.simple.policy.common.service.ProrationService;

/** Refund = annual premium in force × remaining days / term days. */
@Component
public class SimulateCancellationTask implements SimulateCancellationTaskInterface {

    private final PolicyContext context;
    private final Clock clock;

    public SimulateCancellationTask(PolicyContext context, Clock clock) {
        this.context = context;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public CancellationSimulationResponse execute(UUID policyId, LocalDate effectiveDate) {
        var loaded = context.load(policyId, LocalDate.now(clock));
        loaded.requireChangeable(effectiveDate, "Cancellation");
        var policy = loaded.policy();
        var annualPremium = loaded.versionAt(effectiveDate).annualPremium();
        long termDays = loaded.termDays();
        long remainingDays = loaded.remainingDays(effectiveDate);
        return new CancellationSimulationResponse(policyId, annualPremium, effectiveDate, policy.startDate(),
                policy.endDate(), termDays, remainingDays,
                ProrationService.prorate(annualPremium, remainingDays, termDays), policy.currency());
    }
}
