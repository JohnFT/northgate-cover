package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.SearchQuotesTaskInterface;

import java.time.Clock;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.models.QuoteFilter;
import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.marshallers.QuoteMarshaller;
import com.northgate.simple.defaults.repositories.QuoteRepository;
import com.northgate.simple.defaults.repositories.QuoteSpecifications;
import org.springframework.data.domain.PageRequest;
import com.northgate.simple.defaults.repositories.UserRepository;

@Component
public class SearchQuotesTask implements SearchQuotesTaskInterface {

    private final QuoteRepository quotes;
    private final UserRepository users;
    private final Clock clock;

    public SearchQuotesTask(QuoteRepository quotes, UserRepository users, Clock clock) {
        this.quotes = quotes;
        this.users = users;
        this.clock = clock;
    }

    @Override
    public PageResult<QuoteResponse> execute(QuoteFilter filter, int page, int size) {
        var now = clock.instant();
        var found = quotes.findAll(QuoteSpecifications.of(filter, now),
                PageRequest.of(page, size, QuoteSpecifications.sort(filter)));
        var result = PageResult.of(found.getContent(), page, size, found.getTotalElements());
        var names = users.fullNames(result.content().stream()
                .flatMap(q -> Stream.of(q.createdBy(), q.reviewedBy())).toList());
        return result.map(q -> QuoteMarshaller.toResponse(q, names, now));
    }
}
