package com.northgate.insurance.projection.internal.application.ports;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;

/**
 * Write side of the quote read model. Every update requires the row to be at
 * {@code stamp.previousVersion()}; otherwise it fails with
 * {@code ProjectionIntegrityException}. All methods require an active
 * transaction.
 */
public interface QuoteProjectionRepositoryInterface {

    void insertCreated(QuoteSummary summary);

    void recordReview(
            UUID quoteId,
            QuoteReviewStatus reviewStatus,
            Instant reviewedAt,
            UUID reviewedBy,
            String reviewReason,
            VersionStamp stamp);

    void recordIssuance(
            UUID quoteId,
            UUID policyId,
            Instant issuedAt,
            VersionStamp stamp);
}
