package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.projection.internal.application.models.VersionCompleteness.State;
import com.northgate.insurance.projection.internal.application.ordering.VersionGapAnalyzer;
import com.northgate.insurance.projection.internal.application.ordering.VersionManifestCompletenessPolicy;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.QuoteStream;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;

class VersionManifestCompletenessPolicyTest {

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    private final VersionManifestCompletenessPolicy policies = VersionManifestCompletenessPolicy.forPolicies();

    private final PolicyStream stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001");

    @Test
    void policyVersionNeedsItsLifecycleAndMovementsEvents() {
        var v1 = stream.issue(NOW, "100000.00", "1200.00");

        assertThat(policies.evaluate(1, List.of()).state()).isEqualTo(State.INCOMPLETE);
        assertThat(policies.evaluate(1, List.of(v1.lifecycle())).state()).isEqualTo(State.INCOMPLETE);
        assertThat(policies.evaluate(1, List.of(v1.movements())).state()).isEqualTo(State.INCOMPLETE);
        assertThat(policies.evaluate(1, v1.inOrder()).state()).isEqualTo(State.COMPLETE);
    }

    @Test
    void sequenceGapsAndImpossibleCompositionsAreDistinguished() {
        var v1 = stream.issue(NOW, "100000.00", "1200.00");
        var v2 = stream.endorse(2, NOW, 2, 1, LocalDate.parse("2027-03-01"),
                "100000.00", "150000.00", "1200.00", "1800.00", "400.00");

        var lifecycleAtSequence2 = IntegrationEventFixtures.withVersion(v2.lifecycle(), 2, 2);
        assertThat(policies.evaluate(2, List.of(lifecycleAtSequence2)).state())
                .as("sequence 1 still missing").isEqualTo(State.INCOMPLETE);

        assertThat(policies.evaluate(2, List.of(v2.lifecycle(),
                IntegrationEventFixtures.withVersion(v2.movements(), 2, 3))).state())
                .as("beyond the manifest").isEqualTo(State.INVALID);

        assertThat(policies.evaluate(1, List.of(IntegrationEventFixtures.withVersion(v2.lifecycle(), 1, 1))).state())
                .as("endorsement as version 1").isEqualTo(State.INVALID);

        assertThat(policies.evaluate(2, List.of(IntegrationEventFixtures.withVersion(v1.lifecycle(), 2, 1))).state())
                .as("issuance after version 1").isEqualTo(State.INVALID);

        assertThat(policies.evaluate(2, List.of(v2.lifecycle(),
                IntegrationEventFixtures.withVersion(v2.lifecycle(), 2, 2))).state())
                .as("two lifecycle events").isEqualTo(State.INVALID);
    }

    @Test
    void quoteVersionsHaveExactlyOneEvent() {
        var quotes = VersionManifestCompletenessPolicy.forQuotes();
        var quote = new QuoteStream();
        var created = quote.created(NOW, NOW.plusSeconds(60), ReviewStatus.NOT_REQUIRED, "Shop");

        assertThat(quotes.evaluate(1, List.of(created)).state()).isEqualTo(State.COMPLETE);
        assertThat(quotes.evaluate(2, List.of(quote.approved(2, NOW))).state()).isEqualTo(State.COMPLETE);
        assertThat(quotes.evaluate(2, List.of(IntegrationEventFixtures.withVersion(created, 2, 1))).state())
                .isEqualTo(State.INVALID);
        assertThat(quotes.evaluate(2, List.of(IntegrationEventFixtures.withVersion(quote.approved(2, NOW), 2, 2)))
                .state()).isEqualTo(State.INVALID);
    }

    @Test
    void gapAnalyzerReportsMissingAndIncompleteVersions() {
        var v2 = stream.endorse(2, NOW, 2, 1, LocalDate.parse("2027-03-01"),
                "100000.00", "150000.00", "1200.00", "1800.00", "400.00");
        var v4 = stream.cancel(4, NOW, UUID.randomUUID(), LocalDate.parse("2027-06-01"), "-100.00");

        var report = new VersionGapAnalyzer().analyze(1, List.of(v2.lifecycle(), v4.lifecycle(), v4.movements()),
                policies);

        assertThat(report.missingVersions()).containsExactly(3L);
        assertThat(report.incompleteVersions()).containsExactly(2L);
    }
}
