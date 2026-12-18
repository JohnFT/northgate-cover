package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.projection.internal.application.models.VersionCompleteness.State;
import com.northgate.insurance.projection.internal.application.ordering.DeclaredCountCompletenessPolicy;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Completeness of one aggregate version from the declared event count (schema 2). */
class DeclaredCountCompletenessPolicyTest {

    private static final Instant AT = Instant.parse("2027-01-10T09:00:00Z");

    private final DeclaredCountCompletenessPolicy policy = DeclaredCountCompletenessPolicy.forPolicies();

    private final PolicyStream stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-009001");

    @Test
    void versionIsCompleteOnlyWhenAllDeclaredEventsArePresent() {
        var issue = stream.issue(AT, "100000.00", "340.00");

        assertThat(issue.lifecycle().versionEventCount()).isEqualTo(2);
        assertThat(policy.evaluate(1, List.of(issue.lifecycle())).state()).isEqualTo(State.INCOMPLETE);
        assertThat(policy.evaluate(1, List.of(issue.movements())).state()).isEqualTo(State.INCOMPLETE);
        assertThat(policy.evaluate(1, issue.reversed()).state()).isEqualTo(State.COMPLETE);
    }

    @Test
    void contradictoryCountsAndMixedSchemasAreInvalid() {
        var issue = stream.issue(AT, "100000.00", "340.00");

        IntegrationEvent otherCount = issue.movements().withVersionEventCount(3);
        assertThat(policy.evaluate(1, List.of(issue.lifecycle(), otherCount)).state()).isEqualTo(State.INVALID);

        IntegrationEvent legacy = IntegrationEventFixtures.asLegacySchema1(issue.movements());
        assertThat(policy.evaluate(1, List.of(issue.lifecycle(), legacy)).state()).isEqualTo(State.INVALID);
    }

    @Test
    void initialLifecycleEventMustOpenVersionOne() {
        var issue = stream.issue(AT, "100000.00", "340.00");
        var issueAsVersion2 = List.of(
                IntegrationEventFixtures.withVersion(issue.lifecycle(), 2, 1),
                IntegrationEventFixtures.withVersion(issue.movements(), 2, 2));

        assertThat(policy.evaluate(2, issueAsVersion2).state()).isEqualTo(State.INVALID);
    }

    @Test
    void legacyVersionsUseTheEventTypeManifest() {
        var issue = stream.issue(AT, "100000.00", "340.00");
        var legacy = issue.inOrder().stream().map(IntegrationEventFixtures::asLegacySchema1).toList();

        assertThat(policy.evaluate(1, legacy).state()).isEqualTo(State.COMPLETE);
        assertThat(policy.evaluate(1, List.of(legacy.getFirst())).state()).isEqualTo(State.INCOMPLETE);
    }
}
