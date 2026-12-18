package com.northgate.simple.defaults.controllers;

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

import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.models.QuoteFilter;
import com.northgate.simple.defaults.beans.request.CreateQuoteRequest;
import com.northgate.simple.defaults.beans.request.QuoteSimulationRequest;
import com.northgate.simple.defaults.beans.request.ReasonRequest;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.beans.response.QuoteSimulationResponse;
import com.northgate.simple.defaults.interfaces.IssuePolicyTaskInterface;
import com.northgate.simple.defaults.interfaces.CreateQuoteTaskInterface;
import com.northgate.simple.defaults.interfaces.GetQuoteTaskInterface;
import com.northgate.simple.defaults.interfaces.ReviewQuoteTaskInterface;
import com.northgate.simple.defaults.interfaces.SearchQuotesTaskInterface;
import com.northgate.simple.defaults.interfaces.SimulateQuoteTaskInterface;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/quotes")
public class QuoteController {

    private final CreateQuoteTaskInterface create;
    private final SimulateQuoteTaskInterface simulate;
    private final ReviewQuoteTaskInterface review;
    private final GetQuoteTaskInterface get;
    private final SearchQuotesTaskInterface search;
    private final IssuePolicyTaskInterface issue;

    public QuoteController(CreateQuoteTaskInterface create, SimulateQuoteTaskInterface simulate, ReviewQuoteTaskInterface review,
            GetQuoteTaskInterface get, SearchQuotesTaskInterface search, IssuePolicyTaskInterface issue) {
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
    @PreAuthorize("hasAnyRole('RISK_ANALYST', 'ADMIN')")
    public QuoteResponse approve(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return review.execute(id, true, request.reason(), Actor.of(jwt));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('RISK_ANALYST', 'ADMIN')")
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
