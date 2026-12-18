package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionOutcome;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSearchCriteria;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;
import com.northgate.insurance.projection.internal.application.services.ProjectionEventProcessor;
import com.northgate.insurance.projection.internal.application.services.QuoteReadModelQueryService;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.QuoteStream;
import com.northgate.insurance.projection.support.ReadModelPostgres;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;

/** Quote projection end to end, fed by the real Quote integration event mapper. */
@Testcontainers
class QuoteProjectionProcessorTest {

    private static final ProjectionConsumer QUOTE = ProjectionConsumer.QUOTE_SUMMARY;

    private static final Instant CREATED = Instant.parse("2027-01-10T09:00:00Z");

    private static final Instant EXPIRES = CREATED.plusSeconds(30L * 24 * 3600);

    private ReadModelPostgres db;

    private ProjectionEventProcessor processor;

    private QuoteReadModelQueryService queries;

    @BeforeEach
    void setUp() {
        db = ReadModelPostgres.get();
        db.reset();
        processor = db.processor(Clock.fixed(CREATED, ZoneOffset.UTC));
        queries = new QuoteReadModelQueryService(db.quotes(), Clock.fixed(CREATED, ZoneOffset.UTC));
    }

    @Test
    void projectsReviewAndIssuance() {
        var quote = new QuoteStream();
        UUID policyId = UUID.randomUUID();
        Instant approvedAt = CREATED.plusSeconds(3600);
        Instant issuedAt = CREATED.plusSeconds(7200);

        processor.process(QUOTE, quote.created(CREATED, EXPIRES, ReviewStatus.PENDING, "Trattoria Roma"));

        var pending = queries.findById(quote.quoteId(), CREATED).orElseThrow();
        assertThat(pending.businessIdType()).isNull();
        assertThat(pending.businessIdNumber()).isNull();
        assertThat(pending.status()).isEqualTo(QuoteStatus.OPEN);
        assertThat(pending.reviewStatus()).isEqualTo(QuoteReviewStatus.PENDING);
        assertThat(pending.manualReviewRequired()).isTrue();
        assertThat(pending.insuredValue()).isEqualTo(IntegrationEventFixtures.eur("600000.00"));
        assertThat(pending.annualPremium()).isEqualTo(IntegrationEventFixtures.eur("21000.00"));
        assertThat(pending.createdAt()).isEqualTo(CREATED);
        assertThat(pending.expiresAt()).isEqualTo(EXPIRES);
        assertThat(pending.marketId()).isEqualTo("EXERCISE_EUR");
        assertThat(pending.createdBy()).isEqualTo(IntegrationEventFixtures.ACTOR.value());

        var ready = new QuoteSearchCriteria(null, null, null, null, null, true);
        var first = new PageQuery(0, 1);
        assertThat(queries.search(ready, first, CREATED).totalElements()).isZero();
        processor.process(QUOTE, quote.approved(2, approvedAt));
        assertThat(queries.search(ready, first, approvedAt).totalElements()).isEqualTo(1);
        assertThat(queries.search(ready, first, EXPIRES).totalElements()).isZero();
        processor.process(QUOTE, quote.issued(3, issuedAt, policyId));

        assertThat(queries.search(ready, first, issuedAt).totalElements()).isZero();
        var issued = queries.findById(quote.quoteId(), EXPIRES.plusSeconds(1)).orElseThrow();
        assertThat(issued.status()).as("issued is final, even after expiry").isEqualTo(QuoteStatus.ISSUED);
        assertThat(issued.reviewStatus()).isEqualTo(QuoteReviewStatus.APPROVED);
        assertThat(issued.reviewedAt()).isEqualTo(approvedAt);
        assertThat(issued.reviewedBy()).isEqualTo(IntegrationEventFixtures.ACTOR.value());
        assertThat(issued.reviewReason()).isEqualTo("OK");
        assertThat(issued.policyId()).isEqualTo(policyId);
        assertThat(issued.issuedAt()).isEqualTo(issuedAt);
        assertThat(issued.aggregateVersion()).isEqualTo(3);
    }

    @Test
    void projectsRejectionDespiteTheProducerEventTypeDefect() {
        var quote = new QuoteStream();
        // Schema-1 rejections were published as "QuoteCreated" with aggregate
        // type "Quote" (fixed in schema 2, ADR 0004); they must still project.
        var rejected = IntegrationEventFixtures.asLegacySchema1(quote.rejected(2, CREATED.plusSeconds(60)));

        assertThat(rejected.eventType()).isEqualTo("QuoteCreated");
        assertThat(rejected.aggregateType()).isEqualTo("Quote");

        assertThat(processor.process(QUOTE, rejected).outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(processor.process(QUOTE, quote.created(CREATED, EXPIRES, ReviewStatus.PENDING, "Shop"))
                .appliedVersions()).containsExactly(1L, 2L);

        assertThat(queries.findById(quote.quoteId(), CREATED).orElseThrow().reviewStatus())
                .isEqualTo(QuoteReviewStatus.REJECTED);
    }

    @Test
    void expirationIsDerivedAtQueryTimeWithoutAnyStoredStatusChange() {
        var quote = new QuoteStream();
        processor.process(QUOTE, quote.created(CREATED, EXPIRES, ReviewStatus.NOT_REQUIRED, "Shop"));

        assertThat(queries.findById(quote.quoteId(), EXPIRES.minusMillis(1)).orElseThrow().status())
                .isEqualTo(QuoteStatus.OPEN);
        assertThat(queries.findById(quote.quoteId(), EXPIRES).orElseThrow().status())
                .as("expired from the expiration instant on, like Quote.getStatus")
                .isEqualTo(QuoteStatus.EXPIRED);
        assertThat(db.jdbc().queryForObject("SELECT lifecycle_status FROM read_model.quote_summary", String.class))
                .isEqualTo("OPEN");
    }

    @Test
    void searchFiltersByDerivedStatusAndReviewStatus() {
        var open = new QuoteStream();
        var expired = new QuoteStream();
        var issued = new QuoteStream();
        Instant now = CREATED.plusSeconds(10L * 24 * 3600);

        processor.process(QUOTE, open.created(CREATED, EXPIRES, ReviewStatus.PENDING, "Alpha Bakery"));
        processor.process(QUOTE, expired.created(CREATED, CREATED.plusSeconds(3600), ReviewStatus.NOT_REQUIRED,
                "Beta Office"));
        processor.process(QUOTE, issued.created(CREATED, EXPIRES, ReviewStatus.NOT_REQUIRED, "Alpha Garage"));
        processor.process(QUOTE, issued.issued(2, CREATED.plusSeconds(60), UUID.randomUUID()));

        PageQuery page = new PageQuery(0, 20);

        assertThat(queries.search(new QuoteSearchCriteria(QuoteStatus.OPEN, null, null, null), page, now).content())
                .extracting(view -> view.quoteId()).containsExactly(open.quoteId());
        assertThat(queries.search(new QuoteSearchCriteria(QuoteStatus.EXPIRED, null, null, null), page, now).content())
                .extracting(view -> view.quoteId()).containsExactly(expired.quoteId());
        assertThat(queries.search(new QuoteSearchCriteria(QuoteStatus.ISSUED, null, null, null), page, now).content())
                .extracting(view -> view.quoteId()).containsExactly(issued.quoteId());
        assertThat(queries.search(new QuoteSearchCriteria(null, QuoteReviewStatus.PENDING, null, null), page, now)
                .content()).extracting(view -> view.quoteId()).containsExactly(open.quoteId());
        assertThat(queries.search(new QuoteSearchCriteria(null, null, null, "alpha"), page, now).totalElements())
                .isEqualTo(2);
        assertThat(queries.search(new QuoteSearchCriteria(null, null, "RESTAURANT", null), page, now)
                .totalElements()).isEqualTo(3);
    }
}
