package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.ReviewQuoteTaskInterface;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.models.Enums.QuoteStatus;
import com.northgate.simple.defaults.models.Enums.ReviewStatus;
import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.mappers.EventMapper;
import com.northgate.simple.defaults.rules.QuoteStatusRules;
import com.northgate.simple.defaults.tasks.sync.EventRecorder;
import com.northgate.simple.defaults.repositories.QuoteRepository;

/** Approves or rejects a quote waiting for risk review. */
@Component
public class ReviewQuoteTask implements ReviewQuoteTaskInterface {

    private final QuoteRepository quotes;
    private final GetQuoteTask getQuote;
    private final EventRecorder events;
    private final Clock clock;

    public ReviewQuoteTask(QuoteRepository quotes, GetQuoteTask getQuote, EventRecorder events, Clock clock) {
        this.events = events;
        this.quotes = quotes;
        this.getQuote = getQuote;
        this.clock = clock;
    }

    @Override
    @Transactional
    public QuoteResponse execute(UUID quoteId, boolean approve, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        if (!ReviewStatus.PENDING.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_NOT_PENDING_REVIEW", "Only quotes pending review can be decided");
        }
        if (!QuoteStatus.OPEN.name().equals(QuoteStatusRules.status(quote, now))) {
            throw ApiException.conflict("QUOTE_EXPIRED", "The quote is no longer open");
        }
        var decision = approve ? ReviewStatus.APPROVED : ReviewStatus.REJECTED;
        quote.review(decision.name(), now, actor, reason.strip());
        events.quote(approve ? "QuoteApproved" : "QuoteRejected",
                approve ? "quote.quote.approved" : "quote.quote.rejected", quoteId, quote.nextVersion(),
                EventMapper.quoteReviewed(quote));
        return getQuote.execute(quoteId);
    }
}
