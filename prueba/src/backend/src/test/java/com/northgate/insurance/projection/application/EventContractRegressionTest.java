package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.northgate.insurance.projection.internal.application.models.payloads.QuoteCreatedPayload;

import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.QuoteStream;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.application.mappers.UserIntegrationEventMapper;
import com.northgate.insurance.user.internal.domain.events.UserCreated;

/** Producer contract defects fixed by integration event schema 2 (ADR 0004). */
class EventContractRegressionTest {

    private static final Instant AT = Instant.parse("2027-01-10T09:00:00Z");

    @Test
    void quoteRejectionHasItsOwnEventTypeAndQuotesUseTheCanonicalAggregateType() {
        var quote = new QuoteStream();
        var created = quote.created(AT, AT.plusSeconds(86_400), ReviewStatus.PENDING, "Contract Cafe");
        var rejected = quote.rejected(2, AT.plusSeconds(60));

        assertThat(rejected.eventType()).isEqualTo("QuoteRejected");
        assertThat(rejected.routingKey()).isEqualTo("quote.quote.rejected");
        assertThat(created.aggregateType()).isEqualTo("QUOTE");
        assertThat(created.schemaVersion()).isEqualTo(2);
        assertThat(created.versionEventCount()).isEqualTo(1);
    }

    @Test
    void readsLegacyQuoteCreatedWithoutIdentification() {
        var legacy = new QuoteStream().created(AT, AT.plusSeconds(86_400), ReviewStatus.PENDING, "Legacy Cafe");
        assertThat(legacy.payload()).doesNotContain("businessIdType", "businessIdNumber");
        var payload = JsonMapper.builder().build().readValue(legacy.payload(), QuoteCreatedPayload.class);
        assertThat(payload.businessName()).isEqualTo("Legacy Cafe");
        assertThat(payload.businessIdType()).isNull();
        assertThat(payload.businessIdNumber()).isNull();
    }

    @Test
    void policyVersionsDeclareTheirEventCount() {
        var issue = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-009003").issue(AT, "1000.00", "10.00");
        assertThat(issue.inOrder()).allSatisfy(event -> {
            assertThat(event.schemaVersion()).isEqualTo(2);
            assertThat(event.versionEventCount()).isEqualTo(2);
            assertThat(event.aggregateType()).isEqualTo("POLICY");
        });
    }

    @Test
    void userEventsAreAuditOnlyAndNeverReachTheOutbox() {
        var event = new UserCreated(UUID.randomUUID(), UUID.randomUUID(), 1, AT, "someone", "Some", "One",
                UserId.of(UUID.randomUUID().toString()), "Created");

        assertThat(new UserIntegrationEventMapper().map(event,
                new EventContext(UUID.randomUUID(), UUID.randomUUID(), 1))).isEmpty();
    }
}
