package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.GetQuoteTaskInterface;

import java.time.Clock;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.marshallers.QuoteMarshaller;
import com.northgate.simple.defaults.repositories.QuoteRepository;
import com.northgate.simple.defaults.repositories.UserRepository;

@Component
public class GetQuoteTask implements GetQuoteTaskInterface {

    private final QuoteRepository quotes;
    private final UserRepository users;
    private final Clock clock;

    public GetQuoteTask(QuoteRepository quotes, UserRepository users, Clock clock) {
        this.quotes = quotes;
        this.users = users;
        this.clock = clock;
    }

    @Override
    public QuoteResponse execute(UUID quoteId) {
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        return QuoteMarshaller.toResponse(quote, users.fullNames(Arrays.asList(quote.createdBy(), quote.reviewedBy())), clock.instant());
    }
}
