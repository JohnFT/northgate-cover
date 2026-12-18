package com.northgate.simple.quotation.base.task;

import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;
import com.northgate.simple.quotation.base.interfaces.GetQuoteTaskInterface;
import com.northgate.simple.quotation.base.marshaller.QuoteMarshaller;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.repository.QuoteRepository;
import com.northgate.simple.shared.exception.ApiException;

import java.time.Clock;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Component;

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
    public QuoteViewResponse execute(UUID quoteId) {
        var quote = quotes.findById(quoteId)
                .orElseThrow(() -> ApiException.notFound("QUOTE_NOT_FOUND", "Quote " + quoteId + " not found"));
        return QuoteMarshaller.toView(quote, users.fullNames(Arrays.asList(quote.createdBy(), quote.reviewedBy())), clock.instant());
    }
}
