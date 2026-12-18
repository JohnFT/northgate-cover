package com.northgate.simple.quotation.base.controller;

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

import com.northgate.simple.quotation.base.dto.request.CreateQuoteRequest;
import com.northgate.simple.quotation.base.dto.request.QuoteSimulationRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteCommandResponse;
import com.northgate.simple.quotation.base.dto.response.QuoteSimulationResponse;
import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;
import com.northgate.simple.quotation.base.interfaces.CreateQuoteTaskInterface;
import com.northgate.simple.quotation.base.interfaces.GetQuoteTaskInterface;
import com.northgate.simple.quotation.base.interfaces.ReviewQuoteTaskInterface;
import com.northgate.simple.quotation.base.interfaces.SearchQuotesTaskInterface;
import com.northgate.simple.quotation.base.interfaces.SimulateQuoteTaskInterface;
import com.northgate.simple.quotation.common.model.QuoteFilter;
import com.northgate.simple.shared.constants.Enums.BusinessType;
import com.northgate.simple.shared.constants.Enums.QuoteStatus;
import com.northgate.simple.shared.constants.Enums.ReviewStatus;
import com.northgate.simple.shared.dto.ReasonRequest;
import com.northgate.simple.shared.model.PageResult;
import com.northgate.simple.shared.web.Actor;
import com.northgate.simple.shared.web.Paging;

import jakarta.validation.Valid;

/**
 * Quote endpoints of the main backend. The Idempotency-Key header the BFF sends
 * on commands is accepted and ignored (simplification: no replay store).
 */
@RestController
@RequestMapping("/api/quotes")
public class QuoteController {

    private final CreateQuoteTaskInterface create;
    private final SimulateQuoteTaskInterface simulate;
    private final ReviewQuoteTaskInterface review;
    private final GetQuoteTaskInterface get;
    private final SearchQuotesTaskInterface search;

    public QuoteController(CreateQuoteTaskInterface create, SimulateQuoteTaskInterface simulate,
            ReviewQuoteTaskInterface review, GetQuoteTaskInterface get, SearchQuotesTaskInterface search) {
        this.create = create;
        this.simulate = simulate;
        this.review = review;
        this.get = get;
        this.search = search;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('QUOTE_CREATE')")
    public QuoteCommandResponse create(@Valid @RequestBody CreateQuoteRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return create.execute(request, Actor.of(jwt));
    }

    @PostMapping("/simulations")
    @PreAuthorize("hasAuthority('QUOTE_CREATE')")
    public QuoteSimulationResponse simulate(@Valid @RequestBody QuoteSimulationRequest request) {
        return simulate.execute(request);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('QUOTE_READ')")
    public PageResult<QuoteViewResponse> search(
            @RequestParam(required = false) QuoteStatus status,
            @RequestParam(required = false) List<ReviewStatus> reviewStatus,
            @RequestParam(required = false) Boolean readyToIssue,
            @RequestParam(required = false) BusinessType businessType,
            @RequestParam(required = false) String businessName,
            @RequestParam(required = false) String businessIdNumber,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Paging.check(page, size);
        return search.execute(new QuoteFilter(
                status == null ? null : status.name(),
                reviewStatus == null ? List.of() : reviewStatus.stream().map(Enum::name).toList(),
                Boolean.TRUE.equals(readyToIssue),
                businessType == null ? null : businessType.name(),
                blankToNull(businessName),
                blankToNull(businessIdNumber)), page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('QUOTE_READ')")
    public QuoteViewResponse get(@PathVariable UUID id) {
        return get.execute(id);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('QUOTE_APPROVE')")
    public QuoteCommandResponse approve(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return review.execute(id, true, request.reason(), Actor.of(jwt));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('QUOTE_REJECT')")
    public QuoteCommandResponse reject(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return review.execute(id, false, request.reason(), Actor.of(jwt));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
