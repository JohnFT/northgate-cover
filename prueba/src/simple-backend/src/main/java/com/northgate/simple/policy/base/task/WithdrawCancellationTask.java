package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.response.WithdrawCancellationResponse;
import com.northgate.simple.policy.base.interfaces.WithdrawCancellationTaskInterface;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.service.PolicyStatusService;
import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

/** Withdraws a cancellation not yet effective and reverses its refund. */
@Component
public class WithdrawCancellationTask implements WithdrawCancellationTaskInterface {

    private final PolicyContext context;
    private final PolicyRepository policies;
    private final CancellationRepository cancellations;
    private final MovementRepository movements;
    private final EventRecorder events;
    private final Clock clock;

    public WithdrawCancellationTask(PolicyContext context, PolicyRepository policies,
            CancellationRepository cancellations, MovementRepository movements, EventRecorder events, Clock clock) {
        this.context = context;
        this.policies = policies;
        this.cancellations = cancellations;
        this.movements = movements;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public WithdrawCancellationResponse execute(UUID policyId, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var loaded = context.load(policyId, LocalDate.now(clock));
        var cancellation = loaded.openCancellation();
        if (cancellation == null) {
            throw ApiException.conflict("CANCELLATION_NOT_SCHEDULED", "The policy has no scheduled cancellation");
        }
        if (!loaded.today().isBefore(cancellation.effectiveDate())) {
            throw ApiException.conflict("CANCELLATION_ALREADY_EFFECTIVE", "The cancellation is already effective");
        }
        var original = movements.findFirstByCancellationIdAndType(cancellation.id(), "CANCELLATION")
                .orElseThrow(() -> new IllegalStateException("Cancellation " + cancellation.id() + " has no refund"));
        var policy = loaded.policy();
        long aggregateVersion = policy.nextVersion();
        cancellation.withdraw(now, actor, reason.strip());
        cancellations.save(cancellation);
        var reversal = movements.save(new Movement(UUID.randomUUID(), policyId,
                MovementType.CANCELLATION_REVERSAL.name(), original.amount().negate(), original.currency(),
                cancellation.effectiveDate(), null, cancellation.id(), original.id(), reason.strip(), now, actor)
                .atAggregateVersion(aggregateVersion));
        events.policy("CancellationWithdrawn", "policy.cancellation.withdrawn", policyId, aggregateVersion,
                EventMapper.cancellationWithdrawn(cancellation), reversal);
        policies.save(policy);
        var status = PolicyStatusService.status(policy, null, loaded.today());
        return new WithdrawCancellationResponse(policyId, cancellation.id(), aggregateVersion,
                cancellation.effectiveDate(), status.name(), reversal.amount(), reversal.amount(),
                reversal.currency());
    }
}
