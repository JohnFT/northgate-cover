package com.northgate.insurance.projection.internal.application.ports;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSearchCriteria;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;

/** Read side of the quote read model. */
public interface QuoteQueryRepositoryInterface {

    Optional<QuoteSummary> findById(UUID quoteId);

    /**
     * Newest first. A status filter is evaluated at {@code now}.
     */
    ProjectionPage<QuoteSummary> search(
            QuoteSearchCriteria criteria,
            Instant now,
            PageQuery page);
}
