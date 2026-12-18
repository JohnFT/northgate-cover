package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.request.CancelPolicyRequest;
import com.northgate.simple.policy.base.dto.response.CancelPolicyResponse;
import com.northgate.simple.policy.base.interfaces.CancelPolicyTaskInterface;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.service.PolicyStatusService;
import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

/** Schedules the cancellation and records the (negative) refund movement. */
@Component
public class CancelPolicyTask implements CancelPolicyTaskInterface {

    private final SimulateCancellationTask simulate;
    private final PolicyRepository policies;
    private final CancellationRepository cancellations;
    private final MovementRepository movements;
    private final EventRecorder events;
    private final Clock clock;

    public CancelPolicyTask(SimulateCancellationTask simulate, PolicyRepository policies,
            CancellationRepository cancellations, MovementRepository movements, EventRecorder events, Clock clock) {
        this.simulate = simulate;
        this.policies = policies;
        this.cancellations = cancellations;
        this.movements = movements;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CancelPolicyResponse execute(UUID policyId, CancelPolicyRequest request, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var result = simulate.execute(policyId, request.effectiveDate());
        var policy = policies.findById(policyId).orElseThrow();
        long aggregateVersion = policy.nextVersion();
        String reason = request.reason().strip();
        var cancellation = cancellations.save(new Cancellation(UUID.randomUUID(), policyId, request.effectiveDate(),
                reason, now, actor, null, null, null));
        var movement = movements.save(new Movement(UUID.randomUUID(), policyId, MovementType.CANCELLATION.name(),
                result.refund().negate(), result.currency(), request.effectiveDate(), null, cancellation.id(), null,
                reason, now, actor).atAggregateVersion(aggregateVersion));
        events.policy("CancellationScheduled", "policy.cancellation.scheduled", policyId, aggregateVersion,
                EventMapper.cancellationScheduled(cancellation), movement);
        var status = PolicyStatusService.status(policy, cancellation, LocalDate.now(clock));
        return new CancelPolicyResponse(policyId, cancellation.id(), aggregateVersion, status.name(),
                movement.amount().abs(), movement.amount(), movement.currency(), request.effectiveDate());
    }
}
