package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.CreateQuoteTaskInterface;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.beans.request.CreateQuoteRequest;
import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.config.SimpleProperties;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.mappers.EventMapper;
import com.northgate.simple.defaults.mappers.QuoteMapper;
import com.northgate.simple.defaults.marshallers.QuoteMarshaller;
import com.northgate.simple.defaults.repositories.QuoteRepository;
import com.northgate.simple.defaults.repositories.UserRepository;
import com.northgate.simple.defaults.rules.MarketCatalog;
import com.northgate.simple.defaults.rules.RatingRules;
import com.northgate.simple.defaults.tasks.sync.EventRecorder;

/** Rates and stores a quote. Values above the review threshold wait for a risk decision. */
@Component
public class CreateQuoteTask implements CreateQuoteTaskInterface {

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

    @Override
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
        var quote = QuoteMapper.toEntity(request, market, premium, validity, actor, now);
        quotes.save(quote);
        events.quote("QuoteCreated", "quote.quote.created", quote.id(), 1, EventMapper.quoteCreated(quote));
        return QuoteMarshaller.toResponse(quote, users.fullNames(List.of(actor)), now);
    }
}
