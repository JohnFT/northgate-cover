package com.northgate.insurance.projection.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSearchCriteria;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummaryView;
import com.northgate.insurance.projection.internal.application.ports.QuoteQueryRepositoryInterface;

/** Quote queries with the lifecycle evaluated at the query instant. */
public final class QuoteReadModelQueryService {

    private final QuoteQueryRepositoryInterface repository;

    private final QuoteStatusEvaluator evaluator = new QuoteStatusEvaluator();

    private final Clock clock;

    public QuoteReadModelQueryService(QuoteQueryRepositoryInterface repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    public Optional<QuoteSummaryView> findById(UUID quoteId) {
        return findById(quoteId, clock.instant());
    }

    public Optional<QuoteSummaryView> findById(UUID quoteId, Instant now) {
        return repository.findById(quoteId).map(summary -> toView(summary, now));
    }

    public ProjectionPage<QuoteSummaryView> search(QuoteSearchCriteria criteria, PageQuery page) {
        return search(criteria, page, clock.instant());
    }

    public ProjectionPage<QuoteSummaryView> search(QuoteSearchCriteria criteria, PageQuery page, Instant now) {
        return repository.search(criteria, now, page).map(summary -> toView(summary, now));
    }

    private QuoteSummaryView toView(QuoteSummary summary, Instant now) {
        return new QuoteSummaryView(
                summary.quoteId(),
                summary.businessName(),
                summary.businessIdType(), summary.businessIdNumber(),
                summary.businessType(),
                summary.insuredValue(),
                summary.annualPremium(),
                summary.startDate(),
                summary.createdAt(),
                summary.createdBy(),
                summary.expiresAt(),
                evaluator.status(summary.lifecycleStatus(), summary.expiresAt(), now),
                summary.reviewStatus(),
                summary.reviewStatus().requiredManualReview(),
                summary.reviewedAt(),
                summary.reviewedBy(),
                summary.reviewReason(),
                summary.marketId(),
                summary.marketVersion(),
                summary.policyId(),
                summary.issuedAt(),
                summary.stamp().aggregateVersion(),
                summary.stamp().projectedAt(),
                now);
    }
}
