package com.northgate.insurance.policy.internal.application.events;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.policy.internal.domain.events.CancellationScheduled;
import com.northgate.insurance.policy.internal.domain.events.EndorsementWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.CancellationWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.PolicyEndorsed;
import com.northgate.insurance.policy.internal.domain.events.PolicyIssued;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

public class PolicyIntegrationEventMapper
        implements IntegrationEventMapperInterface {

    private static final String AGGREGATE_TYPE = "POLICY";

    /** Schema 2 (ADR 0004): the envelope declares versionEventCount. */
    private static final int SCHEMA_VERSION = 2;

    private final JsonSerializerInterface jsonSerializer;

    public PolicyIntegrationEventMapper(
            JsonSerializerInterface jsonSerializer) {

        this.jsonSerializer = Objects.requireNonNull(
                jsonSerializer,
                "JSON serializer is required");
    }

    @Override
    public Optional<IntegrationEvent> map(
            DomainEventInterface event,
            EventContext context) {

        Objects.requireNonNull(event, "Event is required");
        Objects.requireNonNull(context, "Event context is required");

        return Optional.of(
                switch (event) {

                    case PolicyIssued issued ->
                        mapPolicyIssued(issued, context);

                    case PolicyEndorsed endorsed ->
                        mapPolicyEndorsed(endorsed, context);

                    case CancellationScheduled scheduled ->
                        mapCancellationScheduled(
                                scheduled,
                                context);

                    case EndorsementWithdrawn withdrawn ->
                        mapEndorsementWithdrawn(
                                withdrawn,
                                context);
            case CancellationWithdrawn withdrawn ->
                        mapCancellationWithdrawn(
                                withdrawn,
                                context);
                    case PolicyPremiumMovementsRegistered registered ->
                        mapPremiumMovementsRegistered(
                                registered,
                                context);

                    default -> throw new IllegalArgumentException(
                            "Unsupported policy event: "
                                    + event.eventType());
                });
    }

    private IntegrationEvent mapPolicyIssued(
            PolicyIssued event,
            EventContext context) {

        return createIntegrationEvent(
                event,
                context,
                "policy.policy.issued",
                Map.ofEntries(

                        Map.entry(
                                "policyId",
                                event.aggregateId()),

                        Map.entry(
                                "quoteId",
                                event.quoteId()),

                        Map.entry(
                                "policyNumber",
                                event.policyNumber().toString()),

                        Map.entry(
                                "businessName",
                                event.businessInformation().name()),

                        Map.entry(
                                "businessType",
                                event.businessInformation()
                                        .businessType().name()),

                        Map.entry(
                                "insuredValue",
                                event.insuredValue().amount()),

                        Map.entry(
                                "annualPremium",
                                event.annualPremium().amount()),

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
                                "versionNumber",
                                1L),

                        Map.entry(
                                "marketId",
                                event.marketConfigurationId()
                                        .marketId()),

                        Map.entry(
                                "marketVersion",
                                event.marketConfigurationId()
                                        .version()),

                        Map.entry(
                                "issuedAt",
                                event.occurredAt().toString()),

                        Map.entry(
                                "issuedBy",
                                event.issuedBy().toString()),

                        Map.entry(
                                "reason",
                                event.reason())));
    }

    private IntegrationEvent mapPolicyEndorsed(
            PolicyEndorsed event,
            EventContext context) {

        return createIntegrationEvent(
                event,
                context,
                "policy.policy.endorsed",
                Map.ofEntries(

                        Map.entry(
                                "policyId",
                                event.aggregateId()),

                        Map.entry(
                                "versionNumber",
                                event.versionNumber()),

                        Map.entry(
                                "previousVersionNumber",
                                event.previousVersionNumber()),

                        Map.entry(
                                "previousInsuredValue",
                                event.previousInsuredValue().amount()),

                        Map.entry(
                                "newInsuredValue",
                                event.newInsuredValue().amount()),

                        Map.entry(
                                "previousAnnualPremium",
                                event.previousAnnualPremium().amount()),

                        Map.entry(
                                "newAnnualPremium",
                                event.newAnnualPremium().amount()),

                        Map.entry(
                                "currency",
                                event.newAnnualPremium()
                                        .currency().getCurrencyCode()),

                        Map.entry(
                                "effectiveDate",
                                event.effectiveDate().toString()),

                        Map.entry(
                                "performedBy",
                                event.performedBy().toString()),

                        Map.entry(
                                "reason",
                                event.reason())));
    }

    private IntegrationEvent mapCancellationScheduled(
            CancellationScheduled event,
            EventContext context) {

        return createIntegrationEvent(
                event,
                context,
                "policy.cancellation.scheduled",
                Map.of(

                        "policyId",
                        event.aggregateId(),

                        "cancellationId",
                        event.cancellationId().toString(),

                        "effectiveDate",
                        event.effectiveDate().toString(),

                        "requestedAt",
                        event.occurredAt().toString(),

                        "requestedBy",
                        event.performedBy().toString(),

                        "reason",
                        event.reason()));
    }

    private IntegrationEvent mapEndorsementWithdrawn(
            EndorsementWithdrawn event,
            EventContext context) {

        return createIntegrationEvent(
                event,
                context,
                "policy.endorsement.withdrawn",
                Map.of(

                        "policyId",
                        event.aggregateId(),

                        "versionNumber",
                        Long.toString(event.versionNumber()),

                        "effectiveDate",
                        event.effectiveDate().toString(),

                        "withdrawnAt",
                        event.occurredAt().toString(),

                        "withdrawnBy",
                        event.performedBy().toString(),

                        "withdrawalReason",
                        event.reason()));
    }

    private IntegrationEvent mapCancellationWithdrawn(
            CancellationWithdrawn event,
            EventContext context) {

        return createIntegrationEvent(
                event,
                context,
                "policy.cancellation.withdrawn",
                Map.of(

                        "policyId",
                        event.aggregateId(),

                        "cancellationId",
                        event.cancellationId().toString(),

                        "effectiveDate",
                        event.effectiveDate().toString(),

                        "withdrawnAt",
                        event.occurredAt().toString(),

                        "withdrawnBy",
                        event.performedBy().toString(),

                        "withdrawalReason",
                        event.reason()));
    }

    private IntegrationEvent createIntegrationEvent(
            DomainEventInterface event,
            EventContext context,
            String routingKey,
            Map<String, Object> payload) {

        return new IntegrationEvent(
                event.eventId(),
                event.eventType(),
                SCHEMA_VERSION,
                AGGREGATE_TYPE,
                event.aggregateId(),
                event.aggregateVersion(),
                context.eventSequence(),
                event.occurredAt(),
                context.correlationId(),
                context.causationId(),
                routingKey,
                jsonSerializer.serialize(payload));
    }

    private IntegrationEvent mapPremiumMovementsRegistered(
            PolicyPremiumMovementsRegistered event,
            EventContext context) {

        var movements = event.movements()
                .stream()
                .map(this::mapMovement)
                .toList();

        return createIntegrationEvent(
                event,
                context,
                "policy.premium.movements.registered",
                Map.of(
                        "policyId",
                        event.aggregateId(),

                        "movementCount",
                        movements.size(),

                        "movements",
                        movements));
    }

    private Map<String, Object> mapMovement(
            MovementInformation movement) {

        Map<String, Object> payload = new LinkedHashMap<>();

        payload.put(
                "movementId",
                movement.movementId());

        payload.put(
                "policyId",
                movement.policyId());

        payload.put(
                "type",
                movement.type().name());

        payload.put(
                "amount",
                movement.amount().amount());

        payload.put(
                "currency",
                movement.amount()
                        .currency()
                        .getCurrencyCode());

        payload.put(
                "effectiveDate",
                movement.effectiveDate().toString());

        payload.put(
                "createdAt",
                movement.createdAt().toString());

        payload.put(
                "performedBy",
                movement.performedBy().toString());

        payload.put(
                "reason",
                movement.reason());

        payload.put(
                "policyVersionNumber",
                movement.policyVersionNumber());

        payload.put(
                "cancellationId",
                movement.cancellationId());

        payload.put(
                "relatedMovementId",
                movement.relatedMovementId());

        payload.put(
                "aggregateVersion",
                movement.aggregateVersion());

        return payload;
    }

}