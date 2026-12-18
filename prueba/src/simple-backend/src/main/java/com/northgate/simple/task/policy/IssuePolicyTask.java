package com.northgate.simple.task.policy;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.bean.model.Enums.MovementType;
import com.northgate.simple.bean.model.Enums.Origin;
import com.northgate.simple.bean.model.Enums.QuoteStatus;
import com.northgate.simple.bean.model.Enums.ReviewStatus;
import com.northgate.simple.bean.response.CommandResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.EventMapper;
import com.northgate.simple.mapper.MovementMapper;
import com.northgate.simple.task.sync.EventRecorder;
import com.northgate.simple.mapper.QuoteMapper;
import com.northgate.simple.repository.MovementRepository;
import com.northgate.simple.repository.PolicyNumberRepository;
import com.northgate.simple.repository.PolicyRepository;
import com.northgate.simple.repository.PolicyVersionRepository;
import com.northgate.simple.repository.QuoteRepository;
import com.northgate.simple.rules.ProrationRules;

/** Turns an open, issuable quote into an annual policy with version 1 and its ISSUE movement. */
@Component
public class IssuePolicyTask {

    private final QuoteRepository quotes;
    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final MovementRepository movements;
    private final GetPolicyTask getPolicy;
    private final EventRecorder events;
    private final PolicyNumberRepository policyNumbers;
    private final Clock clock;

    public IssuePolicyTask(QuoteRepository quotes, PolicyRepository policies, PolicyVersionRepository versions,
            MovementRepository movements, GetPolicyTask getPolicy, EventRecorder events,
            PolicyNumberRepository policyNumbers, Clock clock) {
        this.policyNumbers = policyNumbers;
        this.events = events;
        this.quotes = quotes;
        this.policies = policies;
        this.versions = versions;
        this.movements = movements;
        this.getPolicy = getPolicy;
        this.clock = clock;
    }

    @Transactional
    public CommandResponse execute(UUID quoteId, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var today = LocalDate.now(clock);
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        if (!QuoteStatus.OPEN.name().equals(QuoteMapper.status(quote, now))) {
            throw ApiException.conflict("QUOTE_NOT_ISSUABLE", "Only open quotes can be issued");
        }
        if (!ReviewStatus.NOT_REQUIRED.name().equals(quote.reviewStatus())
                && !ReviewStatus.APPROVED.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_REVIEW_REQUIRED", "The quote needs an approved risk review");
        }
        if (quote.startDate().isBefore(today)) {
            throw ApiException.conflict("POLICY_START_DATE_IN_PAST", "Policy cannot start in the past");
        }
        var policy = new Policy(UUID.randomUUID(), policyNumbers.next(today.getYear()), quote.id(),
                quote.businessName(), quote.businessType(), quote.currency(), quote.marketId(),
                quote.marketVersion(), quote.startDate(), ProrationRules.termEnd(quote.startDate()), now, actor,
                reason.strip(), Origin.SIMPLE.name());
        policies.save(policy);
        var first = new PolicyVersion(policy.id(), 1, quote.insuredValue(), quote.annualPremium(),
                quote.startDate(), reason.strip(), now, actor);
        versions.save(first);
        var movement = new Movement(UUID.randomUUID(), policy.id(), MovementType.ISSUE.name(), quote.annualPremium(),
                quote.currency(), quote.startDate(), 1, null, null, reason.strip(), now, actor);
        movements.save(movement);
        quote.markIssued(policy.id());
        events.policy("PolicyIssued", "policy.policy.issued", policy.id(), 1, EventMapper.policyIssued(policy, first),
                movement);
        events.quote("QuoteIssued", "quote.quote.issued", quote.id(), quote.nextVersion(),
                EventMapper.quoteIssued(quote));
        return new CommandResponse(getPolicy.summary(policy.id()), MovementMapper.toResponse(movement));
    }
}
