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
import org.springframework.jdbc.core.JdbcTemplate;
import com.northgate.simple.policy.common.repository.PolicyRepository;

import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

/** Withdraws a endorsement not yet effective and reverses its premium change. */
@Component
public class WithdrawEndorsementTask implements WithdrawEndorsementTaskInterface {

    private final PolicyContext context;
    private final PolicyRepository policies;
    private final JdbcTemplate jdbc;
    private final MovementRepository movements;
    private final EventRecorder events;
    private final Clock clock;

    public WithdrawEndorsementTask(PolicyContext context, PolicyRepository policies,
            JdbcTemplate jdbc, MovementRepository movements, EventRecorder events, Clock clock) {
        this.context = context;
        this.policies = policies;
        this.jdbc = jdbc;
        this.movements = movements;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public WithdrawEndorsementResponse execute(UUID policyId, long number, UUID key, String reason, UUID actor) {
        var replay = jdbc.query("select * from simple.endorsement_withdrawals where actor = ? and request_key = ?", (rs, i) -> {
            if (!policyId.equals(rs.getObject("policy_id")) || number != rs.getLong("version_number") || !reason.equals(rs.getString("reason")))
                throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED", "Different withdrawal for the same key");
            return new WithdrawEndorsementResponse(policyId, number, rs.getLong("aggregate_version"),
                    rs.getDate("effective_date").toLocalDate(), rs.getString("status"), rs.getBigDecimal("amount"),
                    rs.getBigDecimal("amount"), rs.getString("currency"));
        }, actor, key);
        if (!replay.isEmpty()) return replay.getFirst();
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var loaded = context.load(policyId, LocalDate.now(clock));
        var endorsement = loaded.latestVersion();
        if (number <= 1 || number != endorsement.versionNumber() || endorsement.withdrawnAt() != null
                || !endorsement.effectiveDate().isAfter(loaded.today())) {
            throw ApiException.conflict("ENDORSEMENT_NOT_PENDING", "Only the latest pending endorsement can be withdrawn");
        }
        var original = movements.findFirstByPolicyIdAndPolicyVersionNumberAndType(policyId, endorsement.versionNumber(), "ENDORSEMENT").orElseThrow();
        var policy = loaded.policy();
        long aggregateVersion = policy.nextVersion();
        endorsement.withdraw(now, actor, reason.strip());

        var reversal = movements.save(new Movement(UUID.randomUUID(), policyId,
                MovementType.ENDORSEMENT_REVERSAL.name(), original.amount().negate(), original.currency(),
                endorsement.effectiveDate(), endorsement.versionNumber(), null, original.id(), reason.strip(), now, actor)
                .atAggregateVersion(aggregateVersion));
        events.policy("EndorsementWithdrawn", "policy.endorsement.withdrawn", policyId, aggregateVersion,
                EventMapper.endorsementWithdrawn(endorsement), reversal);
        policies.save(policy);
        var status = loaded.status();
        jdbc.update("insert into simple.endorsement_withdrawals values (?,?,?,?,?,?,?,?,?,?)", actor, key, policyId,
                number, reason, aggregateVersion, endorsement.effectiveDate(), status.name(), reversal.amount(), reversal.currency());
        return new WithdrawEndorsementResponse(policyId, number, aggregateVersion,
                endorsement.effectiveDate(), status.name(), reversal.amount(), reversal.amount(),
                reversal.currency());
    }
}
