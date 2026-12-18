package com.northgate.insurance.policy.internal.application.events;

import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.policy.internal.domain.events.CancellationScheduled;
import com.northgate.insurance.policy.internal.domain.events.EndorsementWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.CancellationWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.PolicyEndorsed;
import com.northgate.insurance.policy.internal.domain.events.PolicyIssued;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class PolicyAuditEventMapper
        implements AuditEventMapperInterface {

    private static final String AGGREGATE_TYPE = "POLICY";

    @Override
    public AuditEvent map(DomainEventInterface event) {

        Objects.requireNonNull(event, "Event is required");

        return switch (event) {

            case PolicyIssued issued ->
                mapPolicyIssued(issued);

            case PolicyEndorsed endorsed ->
                mapPolicyEndorsed(endorsed);

            case CancellationScheduled scheduled ->
                mapCancellationScheduled(scheduled);

            case EndorsementWithdrawn withdrawn ->
                mapEndorsementWithdrawn(withdrawn);
            case CancellationWithdrawn withdrawn ->
                mapCancellationWithdrawn(withdrawn);
            case PolicyPremiumMovementsRegistered registered ->
                mapPremiumMovementsRegistered(registered);

            default -> throw new IllegalArgumentException(
                    "Unsupported policy event: "
                            + event.eventType());
        };
    }

    private AuditEvent mapPremiumMovementsRegistered(
            PolicyPremiumMovementsRegistered event) {

        var currency = event.movements()
                .getFirst()
                .amount()
                .currency();

        var netAmount = event.movements()
                .stream()
                .map(movement -> movement.amount().amount())
                .reduce(
                        java.math.BigDecimal.ZERO,
                        java.math.BigDecimal::add);

        return createAuditEvent(
                event,
                "POLICY_PREMIUM_MOVEMENTS_REGISTERED",
                event.performedBy(),
                event.reason(),
                Map.of(
                        "movementCount",
                        String.valueOf(event.movements().size()),

                        "netAmount",
                        netAmount.toPlainString(),

                        "currency",
                        currency.getCurrencyCode()));
    }

    private AuditEvent mapPolicyIssued(
            PolicyIssued event) {

        return createAuditEvent(
                event,
                "POLICY_ISSUED",
                event.issuedBy(),
                event.reason(),
                Map.ofEntries(
                        Map.entry(
                                "quoteId",
                                event.quoteId().toString()),

                        Map.entry(
                                "policyNumber",
                                event.policyNumber().toString()),

                        Map.entry(
                                "businessType",
                                event.businessInformation()
                                        .businessType().name()),

                        Map.entry(
                                "insuredValue",
                                event.insuredValue()
                                        .amount().toPlainString()),

                        Map.entry(
                                "annualPremium",
                                event.annualPremium()
                                        .amount().toPlainString()),

                        Map.entry(
                                "currency",
                                event.annualPremium()
                                        .currency().getCurrencyCode()),

                        Map.entry(
                                "startDate",
                                event.startDate().toString()),

                        Map.entry(
                                "endDate",
                                event.endDate().toString()),

                        Map.entry(
                                "marketId",
                                event.marketConfigurationId()
                                        .marketId()),

                        Map.entry(
                                "marketVersion",
                                String.valueOf(
                                        event.marketConfigurationId()
                                                .version()))));
    }

    private AuditEvent mapPolicyEndorsed(
            PolicyEndorsed event) {

        return createAuditEvent(
                event,
                "POLICY_ENDORSED",
                event.performedBy(),
                event.reason(),
                Map.ofEntries(
                        Map.entry(
                                "versionNumber",
                                String.valueOf(
                                        event.versionNumber())),

                        Map.entry(
                                "previousVersionNumber",
                                String.valueOf(
                                        event.previousVersionNumber())),

                        Map.entry(
                                "previousInsuredValue",
                                event.previousInsuredValue()
                                        .amount().toPlainString()),

                        Map.entry(
                                "newInsuredValue",
                                event.newInsuredValue()
                                        .amount().toPlainString()),

                        Map.entry(
                                "previousAnnualPremium",
                                event.previousAnnualPremium()
                                        .amount().toPlainString()),

                        Map.entry(
                                "newAnnualPremium",
                                event.newAnnualPremium()
                                        .amount().toPlainString()),

                        Map.entry(
                                "currency",
                                event.newAnnualPremium()
                                        .currency().getCurrencyCode()),

                        Map.entry(
                                "effectiveDate",
                                event.effectiveDate().toString())));
    }

    private AuditEvent mapCancellationScheduled(
            CancellationScheduled event) {

        return createAuditEvent(
                event,
                "CANCELLATION_SCHEDULED",
                event.performedBy(),
                event.reason(),
                Map.of(
                        "cancellationId",
                        event.cancellationId().toString(),

                        "effectiveDate",
                        event.effectiveDate().toString()));
    }

    private AuditEvent mapEndorsementWithdrawn(
            EndorsementWithdrawn event) {

        return createAuditEvent(
                event,
                "ENDORSEMENT_WITHDRAWN",
                event.performedBy(),
                event.reason(),
                Map.of(
                        "versionNumber",
                        Long.toString(event.versionNumber()),

                        "effectiveDate",
                        event.effectiveDate().toString()));
    }

    private AuditEvent mapCancellationWithdrawn(
            CancellationWithdrawn event) {

        return createAuditEvent(
                event,
                "CANCELLATION_WITHDRAWN",
                event.performedBy(),
                event.reason(),
                Map.of(
                        "cancellationId",
                        event.cancellationId().toString(),

                        "effectiveDate",
                        event.effectiveDate().toString()));
    }

    private AuditEvent createAuditEvent(
            DomainEventInterface event,
            String action,
            UserId performedBy,
            String reason,
            Map<String, String> metadata) {

        return new AuditEvent(
                event.eventId(),
                AGGREGATE_TYPE,
                event.aggregateId(),
                event.aggregateVersion(),
                action,
                "USER:" + performedBy.value(),
                reason,
                event.occurredAt(),
                metadata);
    }
}