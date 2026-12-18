package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.request.EndorsePolicyRequest;
import com.northgate.simple.policy.base.dto.response.EndorsePolicyResponse;
import com.northgate.simple.policy.base.interfaces.EndorsePolicyTaskInterface;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

@Component
public class EndorsePolicyTask implements EndorsePolicyTaskInterface {

    private final SimulateEndorsementTask simulate;
    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final MovementRepository movements;
    private final EventRecorder events;
    private final Clock clock;

    public EndorsePolicyTask(SimulateEndorsementTask simulate, PolicyRepository policies,
            PolicyVersionRepository versions, MovementRepository movements, EventRecorder events, Clock clock) {
        this.simulate = simulate;
        this.policies = policies;
        this.versions = versions;
        this.movements = movements;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public EndorsePolicyResponse execute(UUID policyId, EndorsePolicyRequest request, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var result = simulate.execute(policyId, request.insuredValue(), request.effectiveDate());
        var policy = policies.findById(policyId).orElseThrow();
        long aggregateVersion = policy.nextVersion();
        var history = versions.findByPolicyIdOrderByVersionNumber(policyId);
        var previous = history.reversed().stream().filter(v -> v.withdrawnAt() == null).findFirst().orElseThrow();
        int next = history.getLast().versionNumber() + 1;
        String reason = request.reason().strip();
        var version = versions.save(new PolicyVersion(policyId, next, result.newInsuredValue(),
                result.newAnnualPremium(), request.effectiveDate(), reason, now, actor)
                .atAggregateVersion(aggregateVersion));
        var movement = movements.save(new Movement(UUID.randomUUID(), policyId, MovementType.ENDORSEMENT.name(),
                result.financialImpact(), result.currency(), request.effectiveDate(), next, null, null, reason, now,
                actor).atAggregateVersion(aggregateVersion));
        events.policy("PolicyEndorsed", "policy.policy.endorsed", policyId, aggregateVersion,
                EventMapper.policyEndorsed(policy, previous, version), movement);
        return new EndorsePolicyResponse(policyId, aggregateVersion, next, result.newAnnualPremium(),
                result.financialImpact(), result.currency(), request.effectiveDate());
    }
}
