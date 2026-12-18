package com.northgate.simple.policy.base.task;

import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.shared.constants.Enums.MovementType;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.request.EndorseRequest;
import com.northgate.simple.policy.base.dto.response.CommandResponse;
import com.northgate.simple.policy.base.interfaces.EndorsePolicyTaskInterface;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Adds a policy version with the new insured value and records the prorated ENDORSEMENT movement. */
@Component
public class EndorsePolicyTask implements EndorsePolicyTaskInterface {

    private final SimulateEndorsementTask simulate;
    private final PolicyVersionRepository versions;
    private final MovementRepository movements;
    private final GetPolicyTask getPolicy;
    private final PolicyRepository policies;
    private final EventRecorder events;
    private final Clock clock;

    public EndorsePolicyTask(SimulateEndorsementTask simulate, PolicyVersionRepository versions,
            MovementRepository movements, GetPolicyTask getPolicy, PolicyRepository policies, EventRecorder events,
            Clock clock) {
        this.policies = policies;
        this.events = events;
        this.simulate = simulate;
        this.versions = versions;
        this.movements = movements;
        this.getPolicy = getPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CommandResponse execute(UUID policyId, EndorseRequest request, UUID actor) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw ApiException.invalid("REASON_REQUIRED", "A reason is required");
        }
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var result = simulate.execute(policyId, request.insuredValue(), request.effectiveDate());
        var previous = versions.findByPolicyIdOrderByVersionNumber(policyId).getLast();
        int next = previous.versionNumber() + 1;
        String reason = request.reason().strip();
        var version = new PolicyVersion(policyId, next, result.proposed().insuredValue(),
                result.proposed().annualPremium(), request.effectiveDate(), reason, now, actor);
        versions.save(version);
        var movement = new Movement(UUID.randomUUID(), policyId, MovementType.ENDORSEMENT.name(),
                result.financialImpact(), result.currency(), request.effectiveDate(), next, null, null, reason, now,
                actor);
        movements.save(movement);
        var policy = policies.findById(policyId).orElseThrow();
        events.policy("PolicyEndorsed", "policy.policy.endorsed", policyId, policy.nextVersion(),
                EventMapper.policyEndorsed(policy, previous, version), movement);
        return new CommandResponse(getPolicy.summary(policyId), PolicyMarshaller.toMovement(movement));
    }
}
