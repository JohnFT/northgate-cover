package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellation;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.services.PolicyStatusEvaluator;
import com.northgate.insurance.projection.internal.application.services.QuoteStatusEvaluator;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;

/** Pins the date rules mirrored from the Policy and Quote aggregates. */
class PolicyStatusEvaluatorTest {

    private static final LocalDate START = LocalDate.parse("2027-02-01");

    private static final LocalDate END = START.plusYears(1).minusDays(1);

    private final PolicyStatusEvaluator evaluator = new PolicyStatusEvaluator();

    @Test
    void statusWithoutCancellation() {
        assertThat(evaluator.status(START, END, null, START.minusDays(1))).isEqualTo(PolicyStatus.PENDING);
        assertThat(evaluator.status(START, END, null, START)).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(evaluator.status(START, END, null, END)).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(evaluator.status(START, END, null, END.plusDays(1))).isEqualTo(PolicyStatus.EXPIRED);
    }

    @Test
    void cancellationPrecedence() {
        LocalDate cancellation = START.plusDays(100);

        assertThat(evaluator.status(START, END, cancellation, START.minusDays(1)))
                .as("pending wins").isEqualTo(PolicyStatus.PENDING);
        assertThat(evaluator.status(START, END, cancellation, cancellation.minusDays(1)))
                .isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED);
        assertThat(evaluator.status(START, END, cancellation, cancellation))
                .as("effective on its date").isEqualTo(PolicyStatus.CANCELLED);
        assertThat(evaluator.status(START, END, cancellation, END.plusDays(30)))
                .as("cancelled wins over expired").isEqualTo(PolicyStatus.CANCELLED);
        assertThat(PolicyStatus.CANCELLATION_SCHEDULED.hasCoverage()).isTrue();
        assertThat(PolicyStatus.CANCELLED.hasCoverage()).isFalse();
    }

    @Test
    void effectiveVersionIsNotTheLatestVersion() {
        var v1 = version(1, START);
        var v2 = version(2, START.plusDays(200));   // future-dated endorsement
        var v3 = version(3, START.plusDays(100));   // created later, effective earlier
        var versions = List.of(v1, v2, v3);

        assertThat(evaluator.versionAt(versions, START, END, START.plusDays(50))).contains(v1);
        assertThat(evaluator.versionAt(versions, START, END, START.plusDays(150))).contains(v3);
        assertThat(evaluator.versionAt(versions, START, END, START.plusDays(250))).contains(v2);
        assertThat(evaluator.versionAt(versions, START, END, END.plusDays(1))).isEmpty();
        assertThat(evaluator.versionAt(versions, START, END, START.minusDays(1))).isEmpty();

        var sameDay = version(4, START.plusDays(200));
        assertThat(evaluator.versionAt(List.of(v1, v2, sameDay), START, END, START.plusDays(200)))
                .as("same effective date: highest version number").contains(sameDay);
    }

    @Test
    void cancellationStatus() {
        var scheduled = new PolicyCancellation(UUID.randomUUID(), PolicyCancellationStatus.SCHEDULED,
                START.plusDays(10), Instant.EPOCH, UUID.randomUUID(), "r", null, null, null);
        var withdrawn = new PolicyCancellation(UUID.randomUUID(), PolicyCancellationStatus.WITHDRAWN,
                START.plusDays(10), Instant.EPOCH, UUID.randomUUID(), "r", Instant.EPOCH, UUID.randomUUID(), "w");

        assertThat(evaluator.cancellationStatus(scheduled, START.plusDays(9))).isEqualTo(PolicyCancellationStatus.SCHEDULED);
        assertThat(evaluator.cancellationStatus(scheduled, START.plusDays(10))).isEqualTo(PolicyCancellationStatus.EFFECTIVE);
        assertThat(evaluator.cancellationStatus(withdrawn, START.plusDays(30))).isEqualTo(PolicyCancellationStatus.WITHDRAWN);
    }

    @Test
    void quoteExpiryIsInclusiveAndIssuedIsFinal() {
        var quotes = new QuoteStatusEvaluator();
        Instant expiresAt = Instant.parse("2027-02-01T00:00:00Z");

        assertThat(quotes.status(QuoteStatus.OPEN, expiresAt, expiresAt.minusNanos(1000))).isEqualTo(QuoteStatus.OPEN);
        assertThat(quotes.status(QuoteStatus.OPEN, expiresAt, expiresAt)).isEqualTo(QuoteStatus.EXPIRED);
        assertThat(quotes.status(QuoteStatus.ISSUED, expiresAt, expiresAt.plusSeconds(1))).isEqualTo(QuoteStatus.ISSUED);
    }

    private static PolicyVersionRecord version(long number, LocalDate effectiveDate) {
        return new PolicyVersionRecord(UUID.randomUUID(), number, number == 1 ? null : number - 1,
                IntegrationEventFixtures.eur("100000.00"), IntegrationEventFixtures.eur("1200.00"), effectiveDate,
                Instant.EPOCH, UUID.randomUUID(), "r", number, UUID.randomUUID(), Instant.EPOCH);
    }
}
