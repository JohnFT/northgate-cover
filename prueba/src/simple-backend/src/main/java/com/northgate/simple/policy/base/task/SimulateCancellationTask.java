package com.northgate.simple.policy.base.task;

import com.northgate.simple.policy.base.dto.response.CancellationSimulationResponse;
import com.northgate.simple.policy.base.interfaces.SimulateCancellationTaskInterface;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.service.ProrationService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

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
                ProrationService.prorate(annualPremium, remainingDays, termDays));
    }
}
