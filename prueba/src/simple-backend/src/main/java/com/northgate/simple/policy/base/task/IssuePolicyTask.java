package com.northgate.simple.policy.base.task;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.response.IssuePolicyResponse;
import com.northgate.simple.policy.base.interfaces.IssuePolicyTaskInterface;
import com.northgate.simple.policy.base.mapper.PolicyMapper;
import com.northgate.simple.policy.common.repository.PolicyNumberRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.quotation.common.repository.QuoteRepository;
import com.northgate.simple.quotation.common.service.QuoteStatusService;
import com.northgate.simple.shared.constants.Enums.MovementType;
import com.northgate.simple.shared.constants.Enums.QuoteStatus;
import com.northgate.simple.shared.constants.Enums.ReviewStatus;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

@Component
public class IssuePolicyTask implements IssuePolicyTaskInterface {

    private final QuoteRepository quotes;
    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final MovementRepository movements;
    private final PolicyNumberRepository policyNumbers;
    private final EventRecorder events;
    private final Clock clock;

    public IssuePolicyTask(QuoteRepository quotes, PolicyRepository policies, PolicyVersionRepository versions,
            MovementRepository movements, PolicyNumberRepository policyNumbers, EventRecorder events, Clock clock) {
        this.quotes = quotes;
        this.policies = policies;
        this.versions = versions;
        this.movements = movements;
        this.policyNumbers = policyNumbers;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public IssuePolicyResponse execute(UUID quoteId, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var today = LocalDate.now(clock);
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        String status = QuoteStatusService.status(quote, now);
        if (QuoteStatus.ISSUED.name().equals(status)) {
            throw ApiException.conflict("QUOTE_ALREADY_ISSUED", "The quote is already issued");
        }
        if (QuoteStatus.EXPIRED.name().equals(status)) {
            throw ApiException.conflict("QUOTE_EXPIRED", "The quote has expired");
        }
        if (ReviewStatus.REJECTED.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_REJECTED", "The quote was rejected by risk review");
        }
        if (ReviewStatus.PENDING.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_REVIEW_REQUIRED", "The quote needs an approved risk review");
        }
        if (quote.startDate().isBefore(today)) {
            throw ApiException.conflict("POLICY_START_DATE_IN_PAST", "Policy cannot start in the past");
        }
        String why = reason.strip();
        var policy = policies.save(PolicyMapper.toEntity(quote, policyNumbers.next(today.getYear()), why, actor, now));
        var first = versions.save(PolicyMapper.firstVersion(policy, quote, why, actor, now).atAggregateVersion(1));
        var movement = movements.save(new Movement(UUID.randomUUID(), policy.id(), MovementType.ISSUE.name(),
                quote.annualPremium(), quote.currency(), quote.startDate(), 1, null, null, why, now, actor)
                .atAggregateVersion(1));
        quote.markIssued(policy.id(), now);
        events.policy("PolicyIssued", "policy.policy.issued", policy.id(), 1, EventMapper.policyIssued(policy, first),
                movement);
        events.quote("QuoteIssued", "quote.quote.issued", quote.id(), quote.nextVersion(),
                EventMapper.quoteIssued(quote));
        return new IssuePolicyResponse(policy.id(), policy.version());
    }
}
