package com.northgate.insurance.projection.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.adapter.out.serialization.JacksonIntegrationEventPayloadReader;
import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.exceptions.ProjectionPayloadException;
import com.northgate.insurance.projection.internal.application.exceptions.UnsupportedIntegrationEventException;
import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionOutcome;
import com.northgate.insurance.projection.internal.application.models.ProjectionResult;
import com.northgate.insurance.projection.internal.application.models.StalledAggregate;
import com.northgate.insurance.projection.internal.application.ordering.VersionManifestCompletenessPolicy;
import com.northgate.insurance.projection.internal.application.ports.StagedEventRepositoryInterface;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyCancellationStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySearchCriteria;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyStatus;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementType;
import com.northgate.insurance.projection.internal.application.projectors.AggregateVersionProjectorInterface;
import com.northgate.insurance.projection.internal.application.projectors.PolicyReadModelProjector;
import com.northgate.insurance.projection.internal.application.projectors.QuoteSummaryProjector;
import com.northgate.insurance.projection.internal.application.services.PolicyReadModelQueryService;
import com.northgate.insurance.projection.internal.application.services.PolicyStatusEvaluator;
import com.northgate.insurance.projection.internal.application.services.ProjectionEventProcessor;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyVersionEvents;
import com.northgate.insurance.projection.support.ReadModelPostgres;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Policy projection end to end on an isolated PostgreSQL, fed by the real
 * Policy integration event mapper.
 */
@Testcontainers
class PolicyProjectionProcessorTest {

    private static final ProjectionConsumer POLICY = ProjectionConsumer.POLICY_READ_MODEL;

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    private static final LocalDate START = LocalDate.parse("2027-02-01");

    private ReadModelPostgres db;

    private ProjectionEventProcessor processor;

    private PolicyReadModelQueryService queries;

    private PolicyStream stream;

    @BeforeEach
    void setUp() {
        db = ReadModelPostgres.get();
        db.reset();
        processor = db.processor(Clock.fixed(NOW, ZoneOffset.UTC));
        queries = new PolicyReadModelQueryService(db.policies(), Clock.fixed(NOW, ZoneOffset.UTC));
        stream = new PolicyStream(START, "POL-2027-000001");
    }

    private ProjectionResult deliver(IntegrationEvent event) {
        return processor.process(POLICY, event);
    }

    @Test
    void appliesACompleteVersionAtomically() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");

        assertThat(deliver(v1.lifecycle()).outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(db.count("policy_summary")).as("no partial policy version is visible").isZero();

        ProjectionResult result = deliver(v1.movements());

        assertThat(result.outcome()).isEqualTo(ProjectionOutcome.APPLIED);
        assertThat(result.appliedVersions()).containsExactly(1L);
        assertThat(result.lastAppliedVersion()).isEqualTo(1);
        assertThat(result.hasGaps()).isFalse();

        var summary = db.policies().findSummary(stream.policyId()).orElseThrow();
        assertThat(summary.policyNumber()).isEqualTo("POL-2027-000001");
        assertThat(summary.quoteId()).isEqualTo(stream.quoteId());
        assertThat(summary.startDate()).isEqualTo(START);
        assertThat(summary.endDate()).isEqualTo(START.plusYears(1).minusDays(1));
        assertThat(summary.netPremium()).isEqualTo(IntegrationEventFixtures.eur("3600.00"));
        assertThat(summary.stamp().aggregateVersion()).isEqualTo(1);
        assertThat(summary.stamp().lastEventId()).isEqualTo(v1.movements().eventId());

        assertThat(db.policies().findVersions(stream.policyId())).singleElement().satisfies(version -> {
            assertThat(version.versionNumber()).isEqualTo(1);
            assertThat(version.insuredValue()).isEqualTo(IntegrationEventFixtures.eur("300000.00"));
            assertThat(version.annualPremium()).isEqualTo(IntegrationEventFixtures.eur("3600.00"));
            assertThat(version.eventId()).isEqualTo(v1.lifecycle().eventId());
        });

        assertThat(db.policies().findMovements(stream.policyId(), new PageQuery(0, 10)).content())
                .singleElement()
                .satisfies(movement -> {
                    assertThat(movement.type()).isEqualTo(PremiumMovementType.ISSUE);
                    assertThat(movement.movementId()).isEqualTo(v1.movementInformation().getFirst().movementId());
                });

        assertThat(db.count("projection_staged_events")).isZero();
        assertThat(db.checkpoints().find(POLICY, stream.policyId()).orElseThrow().lastAppliedVersion()).isEqualTo(1);
    }

    @Test
    void movementsArrivingBeforeTheirLifecycleEventAreStaged() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");

        ProjectionResult staged = deliver(v1.movements());

        assertThat(staged.outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(staged.incompleteVersions()).containsExactly(1L);
        assertThat(db.count("policy_summary")).isZero();
        assertThat(db.count("premium_movement_view")).isZero();

        assertThat(deliver(v1.lifecycle()).appliedVersions()).containsExactly(1L);
        assertThat(db.count("premium_movement_view")).isEqualTo(1);
    }

    @Test
    void outOfOrderVersionsAreAppliedInVersionOrder() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        PolicyVersionEvents v2 = stream.endorse(2, NOW.plusSeconds(60), 2, 1, START.plusDays(10),
                "300000.00", "400000.00", "3600.00", "4800.00", "1150.68");
        UUID cancellationId = UUID.randomUUID();
        PolicyVersionEvents v3 = stream.cancel(3, NOW.plusSeconds(120), cancellationId, START.plusDays(200),
                "-1900.00");

        assertThat(deliver(v3.movements()).outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(deliver(v3.lifecycle()).missingVersions()).containsExactly(1L, 2L);

        ProjectionResult afterV2 = deliver(v2.lifecycle());
        assertThat(afterV2.outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(afterV2.missingVersions()).containsExactly(1L);
        assertThat(afterV2.incompleteVersions()).containsExactly(2L);

        deliver(v2.movements());
        deliver(v1.movements());
        ProjectionResult last = deliver(v1.lifecycle());

        assertThat(last.outcome()).isEqualTo(ProjectionOutcome.APPLIED);
        assertThat(last.appliedVersions()).containsExactly(1L, 2L, 3L);
        assertThat(last.lastAppliedVersion()).isEqualTo(3);
        assertThat(last.hasGaps()).isFalse();
        assertThat(db.count("projection_staged_events")).isZero();

        var summary = db.policies().findSummary(stream.policyId()).orElseThrow();
        assertThat(summary.stamp().aggregateVersion()).isEqualTo(3);
        assertThat(summary.latestVersionNumber()).isEqualTo(2);
        assertThat(summary.cancellationEffectiveDate()).isEqualTo(START.plusDays(200));
        assertThat(summary.netPremium()).isEqualTo(IntegrationEventFixtures.eur("2850.68"));
    }

    @Test
    void detectsMissingVersionsAndSequenceGaps() {
        stream.issue(NOW, "300000.00", "3600.00").inOrder().forEach(this::deliver);
        PolicyVersionEvents v2 = stream.endorse(2, NOW, 2, 1, START.plusDays(10),
                "300000.00", "400000.00", "3600.00", "4800.00", "1150.68");
        PolicyVersionEvents v3 = stream.cancel(3, NOW, UUID.randomUUID(), START.plusDays(200), "-1900.00");

        ProjectionResult gap = deliver(v3.lifecycle());
        assertThat(gap.missingVersions()).containsExactly(2L);
        assertThat(gap.incompleteVersions()).containsExactly(3L);

        ProjectionResult sequenceGap = deliver(v2.movements());
        assertThat(sequenceGap.outcome()).isEqualTo(ProjectionOutcome.STAGED);
        assertThat(sequenceGap.missingVersions()).isEmpty();
        assertThat(sequenceGap.incompleteVersions()).containsExactly(2L, 3L);
        assertThat(sequenceGap.lastAppliedVersion()).isEqualTo(1);

        assertThat(db.stagedEvents().findStalled(POLICY, NOW.plusSeconds(1), 10))
                .singleElement()
                .satisfies(stalled -> {
                    assertThat(stalled.lastAppliedVersion()).isEqualTo(1);
                    assertThat(stalled.lowestStagedVersion()).isEqualTo(2);
                    assertThat(stalled.highestStagedVersion()).isEqualTo(3);
                });
    }

    @Test
    void duplicatesAndStaleEventsChangeNothing() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        PolicyVersionEvents v2 = stream.endorse(2, NOW, 2, 1, START.plusDays(10),
                "300000.00", "400000.00", "3600.00", "4800.00", "1150.68");

        v1.inOrder().forEach(this::deliver);
        deliver(v2.lifecycle());

        assertThat(deliver(v1.lifecycle()).outcome()).isEqualTo(ProjectionOutcome.DUPLICATE);
        assertThat(deliver(v2.lifecycle()).outcome()).as("duplicate of a staged event").isEqualTo(ProjectionOutcome.DUPLICATE);

        IntegrationEvent stale = IntegrationEventFixtures.withNewEventId(v1.movements());
        ProjectionResult staleResult = deliver(stale);

        assertThat(staleResult.outcome()).isEqualTo(ProjectionOutcome.STALE);
        assertThat(staleResult.lastAppliedVersion()).isEqualTo(1);
        assertThat(db.jdbc().queryForObject(
                "SELECT disposition FROM read_model.processed_events WHERE event_id = ?",
                String.class, stale.eventId())).isEqualTo("STALE");

        assertThat(db.count("premium_movement_view")).isEqualTo(1);
        assertThat(db.count("projection_staged_events")).isEqualTo(1);
        assertThat(db.policies().findSummary(stream.policyId()).orElseThrow().stamp().aggregateVersion())
                .isEqualTo(1);
    }

    @Test
    void aDifferentEventInAnOccupiedSlotIsRejectedAndNotMarkedProcessed() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        deliver(v1.lifecycle());

        IntegrationEvent conflicting = IntegrationEventFixtures.withNewEventId(v1.lifecycle());

        assertThatThrownBy(() -> deliver(conflicting)).isInstanceOf(ProjectionIntegrityException.class);
        assertThat(db.processedEvents().contains(POLICY, conflicting.eventId())).isFalse();
    }

    @Test
    void aVersionThatCanNeverBeCompleteIsRejectedEarly() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        PolicyVersionEvents v2 = stream.endorse(2, NOW, 2, 1, START.plusDays(10),
                "300000.00", "400000.00", "3600.00", "4800.00", "1150.68");

        // An endorsement can never be aggregate version 1.
        IntegrationEvent misplaced = IntegrationEventFixtures.withVersion(v2.lifecycle(), 1, 1);
        deliver(v1.movements());

        assertThatThrownBy(() -> deliver(misplaced)).isInstanceOf(ProjectionIntegrityException.class);

        // A third event in a two-event version.
        IntegrationEvent extra = IntegrationEventFixtures.withVersion(v2.movements(), 2, 3);
        assertThatThrownBy(() -> deliver(extra)).isInstanceOf(ProjectionIntegrityException.class);

        assertThat(db.processedEvents().contains(POLICY, misplaced.eventId())).isFalse();
        assertThat(db.processedEvents().contains(POLICY, extra.eventId())).isFalse();
    }

    @Test
    void unsupportedContractsAreRejectedBeforeAnyWrite() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        IntegrationEvent lifecycle = v1.lifecycle();

        // Schemas 1 and 2 are supported (ADR 0004); 3 is a future contract.
        IntegrationEvent newerSchema = new IntegrationEvent(UUID.randomUUID(), lifecycle.eventType(), 3,
                lifecycle.aggregateType(), lifecycle.aggregateId(), 1, 1, 2, lifecycle.occurredAt(),
                lifecycle.correlationId(), lifecycle.causationId(), lifecycle.routingKey(), lifecycle.payload());

        assertThatThrownBy(() -> deliver(newerSchema)).isInstanceOf(UnsupportedIntegrationEventException.class);
        assertThatThrownBy(() -> processor.process(ProjectionConsumer.QUOTE_SUMMARY, lifecycle))
                .isInstanceOf(UnsupportedIntegrationEventException.class);

        assertThat(db.count("processed_events")).isZero();
        assertThat(db.count("projection_checkpoints")).isZero();
    }

    @Test
    void aFailedProjectionRollsBackEverythingAndCanBeRedelivered() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");

        var reader = new JacksonIntegrationEventPayloadReader();
        var failOnce = new AtomicBoolean(true);
        AggregateVersionProjectorInterface policyProjector = new PolicyReadModelProjector(db.policies(), reader);

        AggregateVersionProjectorInterface failingOnce = new AggregateVersionProjectorInterface() {
            @Override
            public ProjectionConsumer consumer() {
                return POLICY;
            }

            @Override
            public void apply(long version, List<IntegrationEvent> events, Instant projectedAt) {
                policyProjector.apply(version, events, projectedAt);
                if (failOnce.getAndSet(false)) {
                    throw new IllegalStateException("simulated failure after writing the read model");
                }
            }
        };

        var flaky = db.processor(Clock.fixed(NOW, ZoneOffset.UTC),
                List.of(new QuoteSummaryProjector(db.quotes(), reader), failingOnce));

        flaky.process(POLICY, v1.lifecycle());

        assertThatThrownBy(() -> flaky.process(POLICY, v1.movements())).isInstanceOf(IllegalStateException.class);

        assertThat(db.processedEvents().contains(POLICY, v1.movements().eventId())).isFalse();
        assertThat(db.processedEvents().contains(POLICY, v1.lifecycle().eventId())).isTrue();
        assertThat(db.count("policy_summary")).isZero();
        assertThat(db.count("policy_version_view")).isZero();
        assertThat(db.count("premium_movement_view")).isZero();
        assertThat(db.stagedEvents().findAll(POLICY, stream.policyId()))
                .extracting(IntegrationEvent::eventId)
                .containsExactly(v1.lifecycle().eventId());
        assertThat(db.checkpoints().find(POLICY, stream.policyId()).orElseThrow().lastAppliedVersion()).isZero();

        ProjectionResult redelivered = flaky.process(POLICY, v1.movements());

        assertThat(redelivered.outcome()).isEqualTo(ProjectionOutcome.APPLIED);
        assertThat(db.count("policy_summary")).isEqualTo(1);
    }

    @Test
    void malformedPayloadIsAPayloadErrorAndIsNotMarkedProcessed() {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        deliver(v1.movements());

        IntegrationEvent broken = IntegrationEventFixtures.withPayload(v1.lifecycle(), "{\"policyId\":\"x\"}");

        assertThatThrownBy(() -> deliver(broken)).isInstanceOf(ProjectionPayloadException.class);
        assertThat(db.processedEvents().contains(POLICY, broken.eventId())).isFalse();
        assertThat(db.count("policy_summary")).isZero();
    }

    @Test
    void preservesVersionAndMovementHistoryAndDerivesStatusFromDates() {
        UUID firstCancellation = UUID.randomUUID();
        UUID secondCancellation = UUID.randomUUID();
        LocalDate endorsementDate = START.plusDays(100);
        LocalDate secondCancellationDate = START.plusDays(300);

        List<PolicyVersionEvents> versions = List.of(
                stream.issue(NOW, "300000.00", "3600.00"),
                // Future-dated endorsement: latest version, not yet effective.
                stream.endorse(2, NOW.plusSeconds(10), 2, 1, endorsementDate,
                        "300000.00", "400000.00", "3600.00", "4800.00", "870.41"),
                stream.cancel(3, NOW.plusSeconds(20), firstCancellation, START.plusDays(200), "-1800.00"),
                stream.withdraw(4, NOW.plusSeconds(30), firstCancellation, START.plusDays(200)),
                stream.cancel(5, NOW.plusSeconds(40), secondCancellation, secondCancellationDate, "-300.00"));

        versions.forEach(version -> version.reversed().forEach(this::deliver));

        List<PolicyVersionRecord> history = db.policies().findVersions(stream.policyId());
        assertThat(history).extracting(PolicyVersionRecord::versionNumber).containsExactly(1L, 2L);
        assertThat(history.get(1).previousVersionNumber()).isEqualTo(1L);
        assertThat(history.get(1).effectiveDate()).isEqualTo(endorsementDate);

        var movements = db.policies().findMovements(stream.policyId(), new PageQuery(0, 50)).content();
        assertThat(movements).extracting(movement -> movement.type()).containsExactly(
                PremiumMovementType.ISSUE,
                PremiumMovementType.ENDORSEMENT,
                PremiumMovementType.CANCELLATION,
                PremiumMovementType.CANCELLATION_REVERSAL,
                PremiumMovementType.CANCELLATION);
        assertThat(movements.get(3).relatedMovementId()).isEqualTo(movements.get(2).movementId());

        BigDecimal sum = movements.stream()
                .map(movement -> movement.amount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        var summary = db.policies().findSummary(stream.policyId()).orElseThrow();
        assertThat(summary.netPremium().amount()).isEqualByComparingTo(sum).isEqualByComparingTo("4170.41");
        assertThat(summary.stamp().aggregateVersion()).isEqualTo(5);

        // Before the start date.
        var pending = queries.findSummary(stream.policyId(), START.minusDays(1)).orElseThrow();
        assertThat(pending.status()).isEqualTo(PolicyStatus.PENDING);
        assertThat(pending.currentVersionNumber()).isNull();
        assertThat(pending.latestVersionNumber()).isEqualTo(2);

        // In force, before the endorsement: the latest version (2) is not the effective one (1).
        var beforeEndorsement = queries.findSummary(stream.policyId(), START.plusDays(50)).orElseThrow();
        assertThat(beforeEndorsement.status()).isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED);
        assertThat(beforeEndorsement.currentVersionNumber()).isEqualTo(1L);
        assertThat(beforeEndorsement.currentAnnualPremium()).isEqualTo(IntegrationEventFixtures.eur("3600.00"));
        assertThat(beforeEndorsement.netPremium()).isEqualTo(IntegrationEventFixtures.eur("4170.41"));

        var afterEndorsement = queries.findSummary(stream.policyId(), endorsementDate).orElseThrow();
        assertThat(afterEndorsement.currentVersionNumber()).isEqualTo(2L);
        assertThat(afterEndorsement.currentInsuredValue()).isEqualTo(IntegrationEventFixtures.eur("400000.00"));

        // The withdrawn cancellation date no longer cancels the policy.
        assertThat(queries.findSummary(stream.policyId(), START.plusDays(250)).orElseThrow().status())
                .isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED);

        var cancelled = queries.findDetails(stream.policyId(), secondCancellationDate).orElseThrow();
        assertThat(cancelled.summary().status()).isEqualTo(PolicyStatus.CANCELLED);
        assertThat(cancelled.summary().currentVersionNumber()).isNull();
        assertThat(cancelled.latestCancellation().cancellationId()).isEqualTo(secondCancellation);
        assertThat(cancelled.latestCancellation().status()).isEqualTo(PolicyCancellationStatus.EFFECTIVE);
        assertThat(cancelled.versions()).hasSize(2);

        // Cancellation takes precedence over expiry after the term.
        assertThat(queries.findSummary(stream.policyId(), stream.endDate().plusDays(5)).orElseThrow().status())
                .isEqualTo(PolicyStatus.CANCELLED);
    }

    @Test
    void withdrawnCancellationIsReportedAsWithdrawn() {
        UUID cancellationId = UUID.randomUUID();
        stream.issue(NOW, "300000.00", "3600.00").inOrder().forEach(this::deliver);
        stream.cancel(2, NOW, cancellationId, START.plusDays(30), "-3300.00").inOrder().forEach(this::deliver);
        stream.withdraw(3, NOW, cancellationId, START.plusDays(30)).inOrder().forEach(this::deliver);

        var details = queries.findDetails(stream.policyId(), START.plusDays(60)).orElseThrow();

        assertThat(details.summary().status()).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(details.summary().cancellationEffectiveDate()).isNull();
        assertThat(details.latestCancellation().status()).isEqualTo(PolicyCancellationStatus.WITHDRAWN);
        assertThat(details.latestCancellation().withdrawalReason()).isEqualTo("Customer changed mind");
        assertThat(details.summary().netPremium()).isEqualTo(IntegrationEventFixtures.eur("3600.00"));
    }

    @Test
    void activeFilterKeepsAScheduledCancellationOnlyUntilItsEffectiveDate() {
        LocalDate effective = LocalDate.parse("2027-06-15");
        var policy = issued(new PolicyStream(effective.minusDays(30), "POL-2027-000201"));
        policy.cancel(2, NOW, UUID.randomUUID(), effective, "-10.00").inOrder().forEach(this::deliver);

        var active = new PolicySearchCriteria(PolicyStatus.ACTIVE, null, null, "POL-2027-000201", null);
        var cancelled = new PolicySearchCriteria(PolicyStatus.CANCELLED, null, null, "POL-2027-000201", null);
        var page = new PageQuery(0, 10);

        // The day before the effective date the policy still provides coverage
        assertThat(queries.search(active, page, effective.minusDays(1)).content()).singleElement()
                .satisfies(view -> assertThat(view.status()).isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED));
        assertThat(queries.search(cancelled, page, effective.minusDays(1)).totalElements()).isZero();

        // From the effective date on it is no longer ACTIVE
        assertThat(queries.search(active, page, effective).totalElements()).isZero();
        assertThat(queries.search(cancelled, page, effective).content()).singleElement()
                .satisfies(view -> assertThat(view.status()).isEqualTo(PolicyStatus.CANCELLED));
        assertThat(queries.search(active, page, effective.plusDays(1)).totalElements()).isZero();
    }

    @Test
    void searchStatusFiltersAgreeWithTheEvaluator() {
        LocalDate asOf = LocalDate.parse("2027-06-01");
        var evaluator = new PolicyStatusEvaluator();
        List<PolicyStream> streams = new ArrayList<>();

        // PENDING
        streams.add(issued(new PolicyStream(asOf.plusDays(1), "POL-2027-000101")));
        // ACTIVE (term contains asOf, no cancellation)
        streams.add(issued(new PolicyStream(asOf.minusDays(10), "POL-2027-000102")));
        // ACTIVE starting exactly on asOf
        streams.add(issued(new PolicyStream(asOf, "POL-2027-000103")));
        // EXPIRED
        streams.add(issued(new PolicyStream(asOf.minusYears(1).minusDays(1), "POL-2027-000104")));
        // CANCELLATION_SCHEDULED
        var scheduled = issued(new PolicyStream(asOf.minusDays(10), "POL-2027-000105"));
        scheduled.cancel(2, NOW, UUID.randomUUID(), asOf.plusDays(1), "-10.00").inOrder().forEach(this::deliver);
        streams.add(scheduled);
        // CANCELLED, effective exactly on asOf
        var cancelled = issued(new PolicyStream(asOf.minusDays(10), "POL-2027-000106"));
        cancelled.cancel(2, NOW, UUID.randomUUID(), asOf, "-10.00").inOrder().forEach(this::deliver);
        streams.add(cancelled);
        // CANCELLED, term already ended (cancellation wins over expiry)
        var cancelledThenExpired = issued(new PolicyStream(asOf.minusYears(1).minusDays(5), "POL-2027-000107"));
        cancelledThenExpired.cancel(2, NOW, UUID.randomUUID(), asOf.minusDays(30), "-10.00")
                .inOrder().forEach(this::deliver);
        streams.add(cancelledThenExpired);

        for (PolicyStatus status : PolicyStatus.values()) {
            var found = queries.search(new PolicySearchCriteria(status, null, null, null, null),
                    new PageQuery(0, 50), asOf).content();

            // ACTIVE means "in force on asOf": it includes policies whose
            // cancellation is scheduled for a later date. Every other filter
            // matches the displayed status exactly.
            Set<PolicyStatus> matching = status == PolicyStatus.ACTIVE
                    ? EnumSet.of(PolicyStatus.ACTIVE, PolicyStatus.CANCELLATION_SCHEDULED)
                    : EnumSet.of(status);

            assertThat(found).as("status %s", status).isNotEmpty();
            assertThat(found).allSatisfy(view -> assertThat(view.status()).isIn(matching));

            long expected = streams.stream()
                    .map(s -> db.policies().findSummary(s.policyId()).orElseThrow())
                    .filter(summary -> matching.contains(evaluator.status(summary, asOf)))
                    .count();

            assertThat(found).as("status %s", status).hasSize((int) expected);
        }

        var all = queries.search(PolicySearchCriteria.any(), new PageQuery(0, 3), asOf);
        assertThat(all.totalElements()).isEqualTo(streams.size());
        assertThat(all.content()).hasSize(3);
        assertThat(all.totalPages()).isEqualTo(3);

        assertThat(queries.search(new PolicySearchCriteria(null, null, "tRaTt", null, null),
                new PageQuery(0, 50), asOf).totalElements()).isEqualTo(streams.size());
        assertThat(queries.search(new PolicySearchCriteria(null, null, "Tratt%", null, null),
                new PageQuery(0, 50), asOf).totalElements()).isZero();
        assertThat(queries.search(new PolicySearchCriteria(null, null, null, "POL-2027-000105", null),
                new PageQuery(0, 50), asOf).content()).singleElement()
                .satisfies(view -> assertThat(view.status()).isEqualTo(PolicyStatus.CANCELLATION_SCHEDULED));
    }

    @Test
    void concurrentDeliveriesOfTheSameAggregateApplyEachVersionOnce() throws Exception {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");
        PolicyVersionEvents v2 = stream.endorse(2, NOW, 2, 1, START.plusDays(10),
                "300000.00", "400000.00", "3600.00", "4800.00", "1150.68");

        List<IntegrationEvent> deliveries = new ArrayList<>();
        for (int copy = 0; copy < 4; copy++) {
            deliveries.addAll(v1.inOrder());
            deliveries.addAll(v2.inOrder());
        }

        // Committed beforehand: only the checkpoint row lock can serialize the deliveries.
        db.readCommitted().executeWithoutResult(status -> db.checkpoints().lock(POLICY, stream.policyId(), NOW));

        var barrier = new CyclicBarrier(deliveries.size());
        ExecutorService executor = Executors.newFixedThreadPool(deliveries.size());

        try {
            List<Future<ProjectionResult>> results = new ArrayList<>();
            for (IntegrationEvent event : deliveries) {
                results.add(executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return deliver(event);
                }));
            }

            List<ProjectionOutcome> outcomes = new ArrayList<>();
            for (Future<ProjectionResult> result : results) {
                outcomes.add(result.get(60, TimeUnit.SECONDS).outcome());
            }

            assertThat(outcomes).filteredOn(outcome -> outcome == ProjectionOutcome.DUPLICATE).hasSize(12);
            assertThat(outcomes).filteredOn(outcome -> outcome != ProjectionOutcome.DUPLICATE).hasSize(4);
        } finally {
            executor.shutdownNow();
        }

        assertThat(db.count("processed_events")).isEqualTo(4);
        assertThat(db.count("policy_version_view")).isEqualTo(2);
        assertThat(db.count("premium_movement_view")).isEqualTo(2);
        assertThat(db.count("projection_staged_events")).isZero();
        assertThat(db.checkpoints().find(POLICY, stream.policyId()).orElseThrow().lastAppliedVersion()).isEqualTo(2);
    }

    @Test
    void concurrentEventsOfOneVersionNeverLoseTheCompletion() throws Exception {
        PolicyVersionEvents v1 = stream.issue(NOW, "300000.00", "3600.00");

        // Committed beforehand: only the checkpoint row lock can serialize the two deliveries.
        db.readCommitted().executeWithoutResult(status -> db.checkpoints().lock(POLICY, stream.policyId(), NOW));

        var staging = db.stagedEvents();
        var lifecycleStaged = new java.util.concurrent.CountDownLatch(1);

        // Holds the lifecycle delivery's transaction open right after staging.
        StagedEventRepositoryInterface pausingStaging = new StagedEventRepositoryInterface() {
            @Override
            public boolean stage(ProjectionConsumer consumer, IntegrationEvent event, Instant stagedAt) {
                boolean staged = staging.stage(consumer, event, stagedAt);
                if (event.eventId().equals(v1.lifecycle().eventId())) {
                    lifecycleStaged.countDown();
                    sleepQuietly(700);
                }
                return staged;
            }

            @Override
            public List<IntegrationEvent> findVersion(ProjectionConsumer consumer, UUID aggregateId, long version) {
                return staging.findVersion(consumer, aggregateId, version);
            }

            @Override
            public List<IntegrationEvent> findAll(ProjectionConsumer consumer, UUID aggregateId) {
                return staging.findAll(consumer, aggregateId);
            }

            @Override
            public int deleteVersion(ProjectionConsumer consumer, UUID aggregateId, long version) {
                return staging.deleteVersion(consumer, aggregateId, version);
            }

            @Override
            public List<StalledAggregate> findStalled(ProjectionConsumer consumer, Instant before, int limit) {
                return staging.findStalled(consumer, before, limit);
            }
        };

        var reader = new JacksonIntegrationEventPayloadReader();
        var racing = new ProjectionEventProcessor(
                db.processedEvents(),
                db.checkpoints(),
                pausingStaging,
                List.of(VersionManifestCompletenessPolicy.forQuotes(), VersionManifestCompletenessPolicy.forPolicies()),
                List.of(new QuoteSummaryProjector(db.quotes(), reader), new PolicyReadModelProjector(db.policies(), reader)),
                db.transactionManager(),
                Clock.fixed(NOW, ZoneOffset.UTC));

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ProjectionResult> lifecycle = executor.submit(() -> racing.process(POLICY, v1.lifecycle()));
            assertThat(lifecycleStaged.await(10, TimeUnit.SECONDS)).isTrue();
            Future<ProjectionResult> movements = executor.submit(() -> racing.process(POLICY, v1.movements()));

            assertThat(lifecycle.get(30, TimeUnit.SECONDS).outcome()).isEqualTo(ProjectionOutcome.STAGED);
            assertThat(movements.get(30, TimeUnit.SECONDS).outcome())
                    .as("the second delivery waited for the first and saw its staged event")
                    .isEqualTo(ProjectionOutcome.APPLIED);
        } finally {
            executor.shutdownNow();
        }

        assertThat(db.checkpoints().find(POLICY, stream.policyId()).orElseThrow().lastAppliedVersion()).isEqualTo(1);
        assertThat(db.count("policy_summary")).isEqualTo(1);
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private PolicyStream issued(PolicyStream policy) {
        policy.issue(NOW, "300000.00", "3650.00").inOrder().forEach(this::deliver);
        return policy;
    }
}
