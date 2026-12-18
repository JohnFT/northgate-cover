package com.northgate.simple.task.quote;

import java.time.Clock;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.response.QuoteResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.QuoteMapper;
import com.northgate.simple.repository.QuoteRepository;
import com.northgate.simple.repository.UserRepository;

@Component
public class GetQuoteTask {

    private final QuoteRepository quotes;
    private final UserRepository users;
    private final Clock clock;

    public GetQuoteTask(QuoteRepository quotes, UserRepository users, Clock clock) {
        this.quotes = quotes;
        this.users = users;
        this.clock = clock;
    }

    public QuoteResponse execute(UUID quoteId) {
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        return QuoteMapper.toResponse(quote, users.fullNames(Arrays.asList(quote.createdBy(), quote.reviewedBy())), clock.instant());
    }
}
