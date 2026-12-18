package com.northgate.simple.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.QuoteFilter;
import com.northgate.simple.bean.request.CreateQuoteRequest;
import com.northgate.simple.bean.request.QuoteSimulationRequest;
import com.northgate.simple.bean.request.ReasonRequest;
import com.northgate.simple.bean.response.CommandResponse;
import com.northgate.simple.bean.response.QuoteResponse;
import com.northgate.simple.bean.response.QuoteSimulationResponse;
import com.northgate.simple.task.policy.IssuePolicyTask;
import com.northgate.simple.task.quote.CreateQuoteTask;
import com.northgate.simple.task.quote.GetQuoteTask;
import com.northgate.simple.task.quote.ReviewQuoteTask;
import com.northgate.simple.task.quote.SearchQuotesTask;
import com.northgate.simple.task.quote.SimulateQuoteTask;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/quotes")
public class QuoteController {

    private final CreateQuoteTask create;
    private final SimulateQuoteTask simulate;
    private final ReviewQuoteTask review;
    private final GetQuoteTask get;
    private final SearchQuotesTask search;
    private final IssuePolicyTask issue;

    public QuoteController(CreateQuoteTask create, SimulateQuoteTask simulate, ReviewQuoteTask review,
            GetQuoteTask get, SearchQuotesTask search, IssuePolicyTask issue) {
        this.create = create;
        this.simulate = simulate;
        this.review = review;
        this.get = get;
        this.search = search;
        this.issue = issue;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public QuoteResponse create(@Valid @RequestBody CreateQuoteRequest request, @AuthenticationPrincipal Jwt jwt) {
        return create.execute(request, Actor.of(jwt));
    }

    @PostMapping("/simulations")
    public QuoteSimulationResponse simulate(@Valid @RequestBody QuoteSimulationRequest request) {
        return simulate.execute(request);
    }

    @GetMapping
    public PageResult<QuoteResponse> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) List<String> reviewStatus,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String businessName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Paging.check(page, size);
        return search.execute(new QuoteFilter(status, reviewStatus, businessType, businessName), page, size);
    }

    @GetMapping("/{id}")
    public QuoteResponse get(@PathVariable UUID id) {
        return get.execute(id);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public QuoteResponse approve(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return review.execute(id, true, request.reason(), Actor.of(jwt));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('UNDERWRITER', 'ADMIN')")
    public QuoteResponse reject(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return review.execute(id, false, request.reason(), Actor.of(jwt));
    }

    @PostMapping("/{id}/issue")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public CommandResponse issue(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return issue.execute(id, request.reason(), Actor.of(jwt));
    }
}
