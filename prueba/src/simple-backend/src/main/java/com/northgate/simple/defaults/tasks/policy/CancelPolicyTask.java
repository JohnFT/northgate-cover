package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.CancelPolicyTaskInterface;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.models.entity.Cancellation;
import com.northgate.simple.defaults.models.entity.Movement;
import com.northgate.simple.defaults.models.Enums.MovementType;
import com.northgate.simple.defaults.beans.request.CancelRequest;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.mappers.EventMapper;
import com.northgate.simple.defaults.marshallers.MovementMarshaller;
import com.northgate.simple.defaults.repositories.PolicyRepository;
import com.northgate.simple.defaults.tasks.sync.EventRecorder;
import com.northgate.simple.defaults.repositories.CancellationRepository;
import com.northgate.simple.defaults.repositories.MovementRepository;

/** Schedules a cancellation and records the (negative) CANCELLATION refund movement. */
@Component
public class CancelPolicyTask implements CancelPolicyTaskInterface {

    private final SimulateCancellationTask simulate;
    private final CancellationRepository cancellations;
    private final MovementRepository movements;
    private final GetPolicyTask getPolicy;
    private final PolicyRepository policies;
    private final EventRecorder events;
    private final Clock clock;

    public CancelPolicyTask(SimulateCancellationTask simulate, CancellationRepository cancellations,
            MovementRepository movements, GetPolicyTask getPolicy, PolicyRepository policies, EventRecorder events,
            Clock clock) {
        this.policies = policies;
        this.events = events;
        this.simulate = simulate;
        this.cancellations = cancellations;
        this.movements = movements;
        this.getPolicy = getPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CommandResponse execute(UUID policyId, CancelRequest request, UUID actor) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw ApiException.invalid("REASON_REQUIRED", "A reason is required");
        }
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var result = simulate.execute(policyId, request.effectiveDate());
        String reason = request.reason().strip();
        var cancellation = new Cancellation(UUID.randomUUID(), policyId, request.effectiveDate(), reason, now, actor,
                null, null, null);
        cancellations.save(cancellation);
        var movement = new Movement(UUID.randomUUID(), policyId, MovementType.CANCELLATION.name(),
                result.refund().negate(), result.currency(), request.effectiveDate(), null, cancellation.id(), null,
                reason, now, actor);
        movements.save(movement);
        events.policy("CancellationScheduled", "policy.cancellation.scheduled", policyId,
                policies.findById(policyId).orElseThrow().nextVersion(), EventMapper.cancellationScheduled(cancellation), movement);
        return new CommandResponse(getPolicy.summary(policyId), MovementMarshaller.toResponse(movement));
    }
}
