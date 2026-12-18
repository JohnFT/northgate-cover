package com.northgate.simple.policy.base.task;

import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.shared.constants.Enums.MovementType;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.response.CommandResponse;
import com.northgate.simple.policy.base.interfaces.WithdrawCancellationTaskInterface;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Withdraws a scheduled cancellation before its effective date and reverses its
 * refund with a compensating CANCELLATION_REVERSAL movement.
 */
@Component
public class WithdrawCancellationTask implements WithdrawCancellationTaskInterface {

    private final PolicyContext context;
    private final CancellationRepository cancellations;
    private final MovementRepository movements;
    private final GetPolicyTask getPolicy;
    private final PolicyRepository policies;
    private final EventRecorder events;
    private final Clock clock;

    public WithdrawCancellationTask(PolicyContext context, CancellationRepository cancellations,
            MovementRepository movements, GetPolicyTask getPolicy, PolicyRepository policies, EventRecorder events,
            Clock clock) {
        this.policies = policies;
        this.events = events;
        this.context = context;
        this.cancellations = cancellations;
        this.movements = movements;
        this.getPolicy = getPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CommandResponse execute(UUID policyId, String reason, UUID actor) {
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
                .orElseThrow(() -> ApiException.conflict("CANCELLATION_MOVEMENT_MISSING",
                        "The cancellation has no refund movement"));
        cancellation.withdraw(now, actor, reason.strip());
        cancellations.save(cancellation);
        var reversal = new Movement(UUID.randomUUID(), policyId, MovementType.CANCELLATION_REVERSAL.name(),
                original.amount().negate(), original.currency(), cancellation.effectiveDate(), null,
                cancellation.id(), original.id(), reason.strip(), now, actor);
        movements.save(reversal);
        events.policy("CancellationWithdrawn", "policy.cancellation.withdrawn", policyId,
                loaded.policy().nextVersion(), EventMapper.cancellationWithdrawn(cancellation), reversal);
        policies.save(loaded.policy());
        return new CommandResponse(getPolicy.summary(policyId), PolicyMarshaller.toMovement(reversal));
    }
}
