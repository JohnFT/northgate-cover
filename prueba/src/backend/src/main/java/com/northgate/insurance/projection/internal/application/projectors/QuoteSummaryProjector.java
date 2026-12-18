package com.northgate.insurance.projection.internal.application.projectors;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.payloads.QuoteCreatedPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.QuoteIssuedPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.QuoteReviewedPayload;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;
import com.northgate.insurance.projection.internal.application.ports.IntegrationEventPayloadReaderInterface;
import com.northgate.insurance.projection.internal.application.ports.QuoteProjectionRepositoryInterface;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Projects quote versions into {@code quote_summary}. Each quote version is a
 * single event.
 */
public final class QuoteSummaryProjector implements AggregateVersionProjectorInterface {

    private final QuoteProjectionRepositoryInterface repository;

    private final IntegrationEventPayloadReaderInterface payloadReader;

    public QuoteSummaryProjector(
            QuoteProjectionRepositoryInterface repository,
            IntegrationEventPayloadReaderInterface payloadReader) {

        this.repository = Objects.requireNonNull(repository);
        this.payloadReader = Objects.requireNonNull(payloadReader);
    }

    @Override
    public ProjectionConsumer consumer() {
        return ProjectionConsumer.QUOTE_SUMMARY;
    }

    @Override
    public void apply(long aggregateVersion, List<IntegrationEvent> events, Instant projectedAt) {

        if (events.size() != 1) {
            throw new ProjectionIntegrityException(
                    "A quote version has exactly one event, got " + events.size());
        }

        IntegrationEvent event = events.getFirst();
        VersionStamp stamp = new VersionStamp(aggregateVersion, event.eventId(), projectedAt);

        switch (ProjectedEventKind.resolve(consumer(), event)) {

            case QUOTE_CREATED -> created(event, stamp);

            case QUOTE_APPROVED -> reviewed(event, stamp, QuoteReviewStatus.APPROVED);

            case QUOTE_REJECTED -> reviewed(event, stamp, QuoteReviewStatus.REJECTED);

            case QUOTE_ISSUED -> issued(event, stamp);

            default -> throw new ProjectionIntegrityException(
                    "Unexpected quote event " + event.routingKey());
        }
    }

    private void created(IntegrationEvent event, VersionStamp stamp) {

        QuoteCreatedPayload payload = payloadReader.read(event, QuoteCreatedPayload.class);

        var currency = payload.currencyUnit();

        repository.insertCreated(new QuoteSummary(
                event.aggregateId(),
                payload.businessName(),
                payload.businessIdType(), payload.businessIdNumber(),
                payload.businessType(),
                new Money(payload.insuredValue(), currency),
                new Money(payload.annualPremium(), currency),
                payload.startDate(),
                event.occurredAt(),
                payload.createdBy(),
                payload.expiredAt(),
                QuoteStatus.OPEN,
                payload.reviewStatus(),
                null,
                null,
                null,
                payload.marketId(),
                payload.marketVersion(),
                null,
                null,
                stamp));
    }

    private void reviewed(IntegrationEvent event, VersionStamp stamp, QuoteReviewStatus expected) {

        QuoteReviewedPayload payload = payloadReader.read(event, QuoteReviewedPayload.class);

        if (payload.reviewStatus() != expected) {
            throw new ProjectionIntegrityException(
                    event.routingKey() + " carries review status " + payload.reviewStatus());
        }

        repository.recordReview(event.aggregateId(), expected, event.occurredAt(),
                payload.reviewedBy(), payload.reviewReason(), stamp);
    }

    private void issued(IntegrationEvent event, VersionStamp stamp) {

        QuoteIssuedPayload payload = payloadReader.read(event, QuoteIssuedPayload.class);

        repository.recordIssuance(event.aggregateId(), payload.policyId(), event.occurredAt(), stamp);
    }
}
