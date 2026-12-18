package com.northgate.simple.task.quote;

import java.time.Clock;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.QuoteFilter;
import com.northgate.simple.bean.response.QuoteResponse;
import com.northgate.simple.mapper.QuoteMapper;
import com.northgate.simple.repository.QuoteRepository;
import com.northgate.simple.repository.QuoteSpecifications;
import org.springframework.data.domain.PageRequest;
import com.northgate.simple.repository.UserRepository;

@Component
public class SearchQuotesTask {

    private final QuoteRepository quotes;
    private final UserRepository users;
    private final Clock clock;

    public SearchQuotesTask(QuoteRepository quotes, UserRepository users, Clock clock) {
        this.quotes = quotes;
        this.users = users;
        this.clock = clock;
    }

    public PageResult<QuoteResponse> execute(QuoteFilter filter, int page, int size) {
        var now = clock.instant();
        var found = quotes.findAll(QuoteSpecifications.of(filter, now),
                PageRequest.of(page, size, QuoteSpecifications.sort(filter)));
        var result = PageResult.of(found.getContent(), page, size, found.getTotalElements());
        var names = users.fullNames(result.content().stream()
                .flatMap(q -> Stream.of(q.createdBy(), q.reviewedBy())).toList());
        return result.map(q -> QuoteMapper.toResponse(q, names, now));
    }
}
