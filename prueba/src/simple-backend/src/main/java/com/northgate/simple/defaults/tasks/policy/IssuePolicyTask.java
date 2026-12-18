package com.northgate.simple.defaults.tasks.policy;

import com.northgate.simple.defaults.interfaces.IssuePolicyTaskInterface;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.models.entity.Movement;
import com.northgate.simple.defaults.models.entity.Policy;
import com.northgate.simple.defaults.models.Enums.MovementType;
import com.northgate.simple.defaults.models.Enums.QuoteStatus;
import com.northgate.simple.defaults.models.Enums.ReviewStatus;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.mappers.EventMapper;
import com.northgate.simple.defaults.mappers.PolicyMapper;
import com.northgate.simple.defaults.marshallers.MovementMarshaller;
import com.northgate.simple.defaults.tasks.sync.EventRecorder;
import com.northgate.simple.defaults.rules.QuoteStatusRules;
import com.northgate.simple.defaults.repositories.MovementRepository;
import com.northgate.simple.defaults.repositories.PolicyNumberRepository;
import com.northgate.simple.defaults.repositories.PolicyRepository;
import com.northgate.simple.defaults.repositories.PolicyVersionRepository;
import com.northgate.simple.defaults.repositories.QuoteRepository;

/** Turns an open, issuable quote into an annual policy with version 1 and its ISSUE movement. */
@Component
public class IssuePolicyTask implements IssuePolicyTaskInterface {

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

    @Override
    @Transactional
    public CommandResponse execute(UUID quoteId, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var today = LocalDate.now(clock);
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        if (!QuoteStatus.OPEN.name().equals(QuoteStatusRules.status(quote, now))) {
            throw ApiException.conflict("QUOTE_NOT_ISSUABLE", "Only open quotes can be issued");
        }
        if (!ReviewStatus.NOT_REQUIRED.name().equals(quote.reviewStatus())
                && !ReviewStatus.APPROVED.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_REVIEW_REQUIRED", "The quote needs an approved risk review");
        }
        if (quote.startDate().isBefore(today)) {
            throw ApiException.conflict("POLICY_START_DATE_IN_PAST", "Policy cannot start in the past");
        }
        var policy = PolicyMapper.toEntity(quote, policyNumbers.next(today.getYear()), reason.strip(), actor, now);
        policies.save(policy);
        var first = PolicyMapper.firstVersion(policy, quote, reason.strip(), actor, now);
        versions.save(first);
        var movement = new Movement(UUID.randomUUID(), policy.id(), MovementType.ISSUE.name(), quote.annualPremium(),
                quote.currency(), quote.startDate(), 1, null, null, reason.strip(), now, actor);
        movements.save(movement);
        quote.markIssued(policy.id());
        events.policy("PolicyIssued", "policy.policy.issued", policy.id(), 1, EventMapper.policyIssued(policy, first),
                movement);
        events.quote("QuoteIssued", "quote.quote.issued", quote.id(), quote.nextVersion(),
                EventMapper.quoteIssued(quote));
        return new CommandResponse(getPolicy.summary(policy.id()), MovementMarshaller.toResponse(movement));
    }
}
