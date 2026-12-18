package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.response.WithdrawEndorsementResponse;
import com.northgate.simple.policy.base.interfaces.WithdrawEndorsementTaskInterface;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

/**
 * Withdraws the pending endorsement before it takes effect: the version is marked withdrawn and
 * an ENDORSEMENT_REVERSAL movement cancels its premium change (the ledger is never edited).
 */
@Component
public class WithdrawEndorsementTask implements WithdrawEndorsementTaskInterface {

    private final PolicyContext context;
    private final PolicyRepository policies;
    private final MovementRepository movements;
    private final EventRecorder events;
    private final Clock clock;

    public WithdrawEndorsementTask(PolicyContext context, PolicyRepository policies,
            MovementRepository movements, EventRecorder events, Clock clock) {
        this.context = context;
        this.policies = policies;
        this.movements = movements;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public WithdrawEndorsementResponse execute(UUID policyId, long number, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var loaded = context.load(policyId, LocalDate.now(clock));
        var endorsement = loaded.latestStandingVersion();
        if (number <= 1 || number != endorsement.versionNumber()
                || !endorsement.effectiveDate().isAfter(loaded.today())) {
            throw ApiException.conflict("ENDORSEMENT_NOT_PENDING", "Only the latest pending endorsement can be withdrawn");
        }
        var original = movements.findFirstByPolicyIdAndPolicyVersionNumberAndType(
                policyId, endorsement.versionNumber(), "ENDORSEMENT").orElseThrow();
        var policy = loaded.policy();
        long aggregateVersion = policy.nextVersion();
        String why = reason.strip();
        endorsement.withdraw(now, actor, why);

        var reversal = movements.save(new Movement(UUID.randomUUID(), policyId,
                MovementType.ENDORSEMENT_REVERSAL.name(), original.amount().negate(), original.currency(),
                endorsement.effectiveDate(), endorsement.versionNumber(), null, original.id(), why, now, actor)
                .atAggregateVersion(aggregateVersion));
        events.policy("EndorsementWithdrawn", "policy.endorsement.withdrawn", policyId, aggregateVersion,
                EventMapper.endorsementWithdrawn(endorsement), reversal);
        policies.save(policy);
        return new WithdrawEndorsementResponse(policyId, number, aggregateVersion, endorsement.effectiveDate(),
                loaded.status().name(), reversal.amount(), reversal.amount(), reversal.currency());
    }
}
