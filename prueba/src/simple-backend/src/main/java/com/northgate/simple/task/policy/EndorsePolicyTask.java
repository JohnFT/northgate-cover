package com.northgate.simple.task.policy;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.bean.model.Enums.MovementType;
import com.northgate.simple.bean.request.EndorseRequest;
import com.northgate.simple.bean.response.CommandResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.MovementMapper;
import com.northgate.simple.repository.MovementRepository;
import com.northgate.simple.repository.PolicyVersionRepository;

/** Adds a policy version with the new insured value and records the prorated ENDORSEMENT movement. */
@Component
public class EndorsePolicyTask {

    private final SimulateEndorsementTask simulate;
    private final PolicyVersionRepository versions;
    private final MovementRepository movements;
    private final GetPolicyTask getPolicy;
    private final Clock clock;

    public EndorsePolicyTask(SimulateEndorsementTask simulate, PolicyVersionRepository versions,
            MovementRepository movements, GetPolicyTask getPolicy, Clock clock) {
        this.simulate = simulate;
        this.versions = versions;
        this.movements = movements;
        this.getPolicy = getPolicy;
        this.clock = clock;
    }

    @Transactional
    public CommandResponse execute(UUID policyId, EndorseRequest request, UUID actor) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw ApiException.invalid("REASON_REQUIRED", "A reason is required");
        }
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var result = simulate.execute(policyId, request.insuredValue(), request.effectiveDate());
        int next = versions.findByPolicy(policyId).getLast().versionNumber() + 1;
        String reason = request.reason().strip();
        versions.insert(new PolicyVersion(policyId, next, result.proposed().insuredValue(),
                result.proposed().annualPremium(), request.effectiveDate(), reason, now, actor));
        var movement = new Movement(UUID.randomUUID(), policyId, MovementType.ENDORSEMENT.name(),
                result.financialImpact(), result.currency(), request.effectiveDate(), next, null, null, reason, now,
                actor);
        movements.insert(movement);
        return new CommandResponse(getPolicy.summary(policyId), MovementMapper.toResponse(movement));
    }
}
