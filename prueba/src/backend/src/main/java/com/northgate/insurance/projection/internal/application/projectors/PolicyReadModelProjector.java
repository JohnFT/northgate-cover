package com.northgate.insurance.projection.internal.application.projectors;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.payloads.CancellationScheduledPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.EndorsementWithdrawnPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.CancellationWithdrawnPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.PolicyEndorsedPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.PolicyIssuedPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.PremiumMovementPayload;
import com.northgate.insurance.projection.internal.application.models.payloads.PremiumMovementsRegisteredPayload;
import com.northgate.insurance.projection.internal.application.models.policy.CancellationChange;
import com.northgate.insurance.projection.internal.application.models.policy.IssuedPolicyProjection;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetails;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionChange;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;
import com.northgate.insurance.projection.internal.application.ports.IntegrationEventPayloadReaderInterface;
import com.northgate.insurance.projection.internal.application.ports.PolicyProjectionRepositoryInterface;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Projects one complete policy aggregate version (lifecycle event plus its
 * premium movements event) into summary, details, version history and
 * movement history, through a single repository call so that the version is
 * written as one unit.
 *
 * <p>
 * Annual premium (per policy version) and net premium (sum of ledger
 * movements) are kept apart. Both are taken from the events; nothing is
 * recalculated here.
 */
public final class PolicyReadModelProjector implements AggregateVersionProjectorInterface {

    private final PolicyProjectionRepositoryInterface repository;

    private final IntegrationEventPayloadReaderInterface payloadReader;

    public PolicyReadModelProjector(
            PolicyProjectionRepositoryInterface repository,
            IntegrationEventPayloadReaderInterface payloadReader) {

        this.repository = Objects.requireNonNull(repository);
        this.payloadReader = Objects.requireNonNull(payloadReader);
    }

    @Override
    public ProjectionConsumer consumer() {
        return ProjectionConsumer.POLICY_READ_MODEL;
    }

    @Override
    public void apply(long aggregateVersion, List<IntegrationEvent> events, Instant projectedAt) {

        IntegrationEvent lifecycle = null;
        IntegrationEvent financial = null;

        for (IntegrationEvent event : events) {
            ProjectedEventKind kind = ProjectedEventKind.resolve(consumer(), event);

            if (kind.isLifecycle()) {
                lifecycle = single(lifecycle, event);
            } else {
                financial = single(financial, event);
            }
        }

        if (lifecycle == null || financial == null) {
            throw new ProjectionIntegrityException(
                    "Policy version " + aggregateVersion + " requires a lifecycle and a movements event");
        }

        UUID policyId = lifecycle.aggregateId();
        IntegrationEvent last = events.getLast();
        VersionStamp stamp = new VersionStamp(aggregateVersion, last.eventId(), projectedAt);

        PremiumMovementsRegisteredPayload movementsPayload = payloadReader.read(
                financial, PremiumMovementsRegisteredPayload.class);

        requireSamePolicy(policyId, movementsPayload.policyId(), financial);

        switch (ProjectedEventKind.resolve(consumer(), lifecycle)) {

            case POLICY_ISSUED -> issued(lifecycle, financial, movementsPayload, stamp);

            case POLICY_ENDORSED -> endorsed(lifecycle, financial, movementsPayload, stamp);

            case CANCELLATION_SCHEDULED -> cancellationScheduled(lifecycle, financial, movementsPayload, stamp);

            case ENDORSEMENT_WITHDRAWN -> {
                var payload = payloadReader.read(lifecycle, EndorsementWithdrawnPayload.class);
                requireSamePolicy(lifecycle.aggregateId(), payload.policyId(), lifecycle);
                var currency = movementsCurrency(movementsPayload);
                var rows = movements(payload.policyId(), currency, movementsPayload, financial, stamp);
                repository.applyVersion(new PolicyVersionChange(payload.policyId(), currency, stamp,
                        null, null, rows, total(rows, currency), payload));
            }
            case CANCELLATION_WITHDRAWN -> cancellationWithdrawn(lifecycle, financial, movementsPayload, stamp);

            default -> throw new ProjectionIntegrityException(
                    "Unexpected policy lifecycle event " + lifecycle.routingKey());
        }
    }

    private void issued(
            IntegrationEvent event,
            IntegrationEvent financial,
            PremiumMovementsRegisteredPayload movementsPayload,
            VersionStamp stamp) {

        PolicyIssuedPayload payload = payloadReader.read(event, PolicyIssuedPayload.class);

        requireSamePolicy(event.aggregateId(), payload.policyId(), event);

        Currency currency = payload.currencyUnit();

        List<PremiumMovementRecord> movements = movements(
                event.aggregateId(), currency, movementsPayload, financial, stamp);

        var summary = new PolicySummary(
                event.aggregateId(),
                payload.policyNumber(),
                payload.quoteId(),
                payload.businessName(),
                payload.businessType(),
                payload.startDate(),
                payload.endDate(),
                currency,
                1L,
                total(movements, currency),
                null,
                payload.issuedAt(),
                stamp);

        var details = new PolicyDetails(
                event.aggregateId(),
                payload.marketId(),
                payload.marketVersion(),
                payload.issuedBy(),
                payload.reason(),
                null,
                stamp.aggregateVersion(),
                stamp.projectedAt());

        var initialVersion = new PolicyVersionRecord(
                event.aggregateId(),
                1L,
                null,
                new Money(payload.insuredValue(), currency),
                new Money(payload.annualPremium(), currency),
                payload.startDate(),
                payload.issuedAt(),
                payload.issuedBy(),
                payload.reason(),
                stamp.aggregateVersion(),
                event.eventId(),
                stamp.projectedAt());

        repository.insertIssued(new IssuedPolicyProjection(summary, details, initialVersion, movements));
    }

    private void endorsed(
            IntegrationEvent event,
            IntegrationEvent financial,
            PremiumMovementsRegisteredPayload movementsPayload,
            VersionStamp stamp) {

        PolicyEndorsedPayload payload = payloadReader.read(event, PolicyEndorsedPayload.class);

        requireSamePolicy(event.aggregateId(), payload.policyId(), event);

        Currency currency = payload.currencyUnit();

        var newVersion = new PolicyVersionRecord(
                event.aggregateId(),
                payload.versionNumber(),
                payload.previousVersionNumber(),
                new Money(payload.newInsuredValue(), currency),
                new Money(payload.newAnnualPremium(), currency),
                payload.effectiveDate(),
                event.occurredAt(),
                payload.performedBy(),
                payload.reason(),
                stamp.aggregateVersion(),
                event.eventId(),
                stamp.projectedAt());

        applyChange(event, financial, movementsPayload, stamp, currency, newVersion, null);
    }

    private void cancellationScheduled(
            IntegrationEvent event,
            IntegrationEvent financial,
            PremiumMovementsRegisteredPayload movementsPayload,
            VersionStamp stamp) {

        CancellationScheduledPayload payload = payloadReader.read(event, CancellationScheduledPayload.class);

        requireSamePolicy(event.aggregateId(), payload.policyId(), event);

        var change = new CancellationChange.Scheduled(
                payload.cancellationId(),
                payload.effectiveDate(),
                payload.requestedAt(),
                payload.requestedBy(),
                payload.reason());

        applyChange(event, financial, movementsPayload, stamp,
                movementsCurrency(movementsPayload), null, change);
    }

    private void cancellationWithdrawn(
            IntegrationEvent event,
            IntegrationEvent financial,
            PremiumMovementsRegisteredPayload movementsPayload,
            VersionStamp stamp) {

        CancellationWithdrawnPayload payload = payloadReader.read(event, CancellationWithdrawnPayload.class);

        requireSamePolicy(event.aggregateId(), payload.policyId(), event);

        var change = new CancellationChange.Withdrawn(
                payload.cancellationId(),
                payload.withdrawnAt(),
                payload.withdrawnBy(),
                payload.withdrawalReason());

        applyChange(event, financial, movementsPayload, stamp,
                movementsCurrency(movementsPayload), null, change);
    }

    private void applyChange(
            IntegrationEvent event,
            IntegrationEvent financial,
            PremiumMovementsRegisteredPayload movementsPayload,
            VersionStamp stamp,
            Currency currency,
            PolicyVersionRecord newVersion,
            CancellationChange cancellation) {

        List<PremiumMovementRecord> movements = movements(
                event.aggregateId(), currency, movementsPayload, financial, stamp);

        repository.applyVersion(new PolicyVersionChange(
                event.aggregateId(),
                currency,
                stamp,
                newVersion,
                cancellation,
                movements,
                total(movements, currency), null));
    }

    private static List<PremiumMovementRecord> movements(
            UUID policyId,
            Currency currency,
            PremiumMovementsRegisteredPayload payload,
            IntegrationEvent financial,
            VersionStamp stamp) {

        List<PremiumMovementRecord> records = new ArrayList<>(payload.movements().size());

        for (PremiumMovementPayload movement : payload.movements()) {

            if (!policyId.equals(movement.policyId())) {
                throw new ProjectionIntegrityException(
                        "Movement " + movement.movementId() + " belongs to another policy");
            }

            if (movement.aggregateVersion() != stamp.aggregateVersion()) {
                throw new ProjectionIntegrityException(
                        "Movement " + movement.movementId() + " belongs to aggregate version "
                                + movement.aggregateVersion());
            }

            if (!currency.equals(movement.currencyUnit())) {
                throw new ProjectionIntegrityException(
                        "Movement " + movement.movementId() + " is not in " + currency);
            }

            records.add(new PremiumMovementRecord(
                    movement.movementId(),
                    policyId,
                    movement.type(),
                    new Money(movement.amount(), currency),
                    movement.effectiveDate(),
                    movement.createdAt(),
                    movement.performedBy(),
                    movement.reason(),
                    movement.policyVersionNumber(),
                    movement.cancellationId(),
                    movement.relatedMovementId(),
                    stamp.aggregateVersion(),
                    financial.eventId(),
                    stamp.projectedAt()));
        }

        return records;
    }

    private static Currency movementsCurrency(PremiumMovementsRegisteredPayload payload) {
        return payload.movements().getFirst().currencyUnit();
    }

    private static Money total(List<PremiumMovementRecord> movements, Currency currency) {
        return movements.stream()
                .map(PremiumMovementRecord::amount)
                .reduce(Money.zero(currency), Money::add);
    }

    private static IntegrationEvent single(IntegrationEvent existing, IntegrationEvent candidate) {
        if (existing != null) {
            throw new ProjectionIntegrityException(
                    "Duplicate event role in version " + candidate.aggregateVersion());
        }
        return candidate;
    }

    private static void requireSamePolicy(UUID policyId, UUID payloadPolicyId, IntegrationEvent event) {
        if (!policyId.equals(payloadPolicyId)) {
            throw new ProjectionIntegrityException(
                    "Payload of " + event.eventId() + " names another policy");
        }
    }
}
