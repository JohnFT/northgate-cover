package com.northgate.simple.task.quote;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.entity.Quote;
import com.northgate.simple.bean.model.Enums.Origin;
import com.northgate.simple.bean.model.Enums.QuoteStatus;
import com.northgate.simple.bean.model.Enums.ReviewStatus;
import com.northgate.simple.bean.request.CreateQuoteRequest;
import com.northgate.simple.bean.response.QuoteResponse;
import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.EventMapper;
import com.northgate.simple.mapper.QuoteMapper;
import com.northgate.simple.repository.QuoteRepository;
import com.northgate.simple.repository.UserRepository;
import com.northgate.simple.rules.MarketCatalog;
import com.northgate.simple.rules.RatingRules;
import com.northgate.simple.task.sync.EventRecorder;

/** Rates and stores a quote. Values above the review threshold wait for a risk decision. */
@Component
public class CreateQuoteTask {

    private final QuoteRepository quotes;
    private final UserRepository users;
    private final MarketCatalog markets;
    private final SimpleProperties properties;
    private final EventRecorder events;
    private final Clock clock;

    public CreateQuoteTask(QuoteRepository quotes, UserRepository users, MarketCatalog markets,
            SimpleProperties properties, EventRecorder events, Clock clock) {
        this.events = events;
        this.quotes = quotes;
        this.users = users;
        this.markets = markets;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public QuoteResponse execute(CreateQuoteRequest request, UUID actor) {
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var today = LocalDate.now(clock);
        int window = properties.quote().startWindowDays();
        if (request.startDate().isBefore(today) || request.startDate().isAfter(today.plusDays(window))) {
            throw ApiException.invalid("INVALID_START_DATE",
                    "Start date must be between today and next " + window + " days");
        }
        var market = markets.forCurrency(request.currency());
        var premium = RatingRules.price(market, request.businessType(), request.insuredValue());
        int validity = request.validityDays() == null ? properties.quote().maxValidityDays() : request.validityDays();
        var quote = new Quote(UUID.randomUUID(), request.businessName().strip(), request.businessIdType().name(),
                request.businessIdNumber().strip(), request.businessType().name(), premium.insuredValue(),
                premium.annualPremium(), market.currency(), market.id(), market.version(), request.startDate(),
                QuoteStatus.OPEN.name(),
                (premium.manualReviewRequired() ? ReviewStatus.PENDING : ReviewStatus.NOT_REQUIRED).name(),
                null, null, null, request.reason().strip(), now, actor, now.plus(Duration.ofDays(validity)), null,
                Origin.SIMPLE.name());
        quotes.insert(quote);
        events.quote("QuoteCreated", "quote.quote.created", quote.id(), 1, EventMapper.quoteCreated(quote));
        return QuoteMapper.toResponse(quote, users.fullNames(List.of(actor)), now);
    }
}
