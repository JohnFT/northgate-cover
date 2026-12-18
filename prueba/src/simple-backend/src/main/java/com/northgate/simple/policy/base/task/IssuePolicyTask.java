package com.northgate.simple.policy.base.task;

import com.northgate.simple.policy.base.marshaller.PolicyMarshaller;
import com.northgate.simple.shared.constants.Enums.QuoteStatus;
import com.northgate.simple.shared.constants.Enums.ReviewStatus;
import com.northgate.simple.shared.constants.Enums.MovementType;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.base.dto.response.CommandResponse;
import com.northgate.simple.policy.base.interfaces.IssuePolicyTaskInterface;
import com.northgate.simple.policy.base.mapper.PolicyMapper;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.repository.PolicyNumberRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.repository.QuoteRepository;
import com.northgate.simple.quotation.common.service.QuoteStatusService;
import com.northgate.simple.shared.exception.ApiException;
import com.northgate.simple.sync.mapper.EventMapper;
import com.northgate.simple.sync.task.EventRecorder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
        if (!QuoteStatus.OPEN.name().equals(QuoteStatusService.status(quote, now))) {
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
        return new CommandResponse(getPolicy.summary(policy.id()), PolicyMarshaller.toMovement(movement));
    }
}
