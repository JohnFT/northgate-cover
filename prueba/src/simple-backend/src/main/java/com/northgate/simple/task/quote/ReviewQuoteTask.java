package com.northgate.simple.task.quote;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.model.Enums.QuoteStatus;
import com.northgate.simple.bean.model.Enums.ReviewStatus;
import com.northgate.simple.bean.response.QuoteResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.EventMapper;
import com.northgate.simple.mapper.QuoteMapper;
import com.northgate.simple.task.sync.EventRecorder;
import com.northgate.simple.repository.QuoteRepository;

/** Approves or rejects a quote waiting for risk review. */
@Component
public class ReviewQuoteTask {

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

    @Transactional
    public QuoteResponse execute(UUID quoteId, boolean approve, String reason, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        if (!ReviewStatus.PENDING.name().equals(quote.reviewStatus())) {
            throw ApiException.conflict("QUOTE_NOT_PENDING_REVIEW", "Only quotes pending review can be decided");
        }
        if (!QuoteStatus.OPEN.name().equals(QuoteMapper.status(quote, now))) {
            throw ApiException.conflict("QUOTE_EXPIRED", "The quote is no longer open");
        }
        var decision = approve ? ReviewStatus.APPROVED : ReviewStatus.REJECTED;
        quotes.updateReview(quoteId, decision.name(), now, actor, reason.strip());
        long version = quotes.nextVersion(quoteId);
        var reviewed = quotes.findById(quoteId).orElseThrow();
        events.quote(approve ? "QuoteApproved" : "QuoteRejected",
                approve ? "quote.quote.approved" : "quote.quote.rejected", quoteId, version,
                EventMapper.quoteReviewed(reviewed));
        return getQuote.execute(quoteId);
    }
}
