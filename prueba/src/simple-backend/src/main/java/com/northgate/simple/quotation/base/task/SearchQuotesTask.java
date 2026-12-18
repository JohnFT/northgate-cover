package com.northgate.simple.quotation.base.task;

import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;
import com.northgate.simple.quotation.base.interfaces.SearchQuotesTaskInterface;
import com.northgate.simple.quotation.base.marshaller.QuoteMarshaller;
import com.northgate.simple.quotation.common.model.QuoteFilter;
import com.northgate.simple.quotation.common.repository.QuoteRepository;
import com.northgate.simple.quotation.common.repository.QuoteSpecifications;
import com.northgate.simple.shared.model.PageResult;

import java.time.Clock;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import org.springframework.data.domain.PageRequest;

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
    public PageResult<QuoteViewResponse> execute(QuoteFilter filter, int page, int size) {
        var now = clock.instant();
        var found = quotes.findAll(QuoteSpecifications.of(filter, now),
                PageRequest.of(page, size, QuoteSpecifications.sort(filter)));
        var result = PageResult.of(found.getContent(), page, size, found.getTotalElements());
        var names = users.fullNames(result.content().stream()
                .flatMap(q -> Stream.of(q.createdBy(), q.reviewedBy())).toList());
        return result.map(q -> QuoteMarshaller.toView(q, names, now));
    }
}
