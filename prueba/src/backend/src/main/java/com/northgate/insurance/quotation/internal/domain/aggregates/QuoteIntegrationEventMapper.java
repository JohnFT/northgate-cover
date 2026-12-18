package com.northgate.insurance.quotation.internal.domain.aggregates;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.quotation.internal.domain.events.QuoteApproved;
import com.northgate.insurance.quotation.internal.domain.events.QuoteCreated;
import com.northgate.insurance.quotation.internal.domain.events.QuoteIssued;
import com.northgate.insurance.quotation.internal.domain.events.QuoteRejected;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

public class QuoteIntegrationEventMapper implements IntegrationEventMapperInterface {
    /**
     * Schema 2 (ADR 0004): the envelope declares versionEventCount. Payloads
     * are unchanged from schema 1. Schema 1 used the aggregate type "Quote"
     * and, for rejections, the event type "QuoteCreated"; consumers keep
     * accepting both for historical events.
     */
    private static final int SCHEMA_VERSION = 2;
    private static final String AGGREGATE_TYPE = "QUOTE";

    private final JsonSerializerInterface jsonSerializer;

    public QuoteIntegrationEventMapper(
            JsonSerializerInterface jsonSerializer) {
        this.jsonSerializer = Objects.requireNonNull(jsonSerializer);
    }

    @Override
    public Optional<IntegrationEvent> map(DomainEventInterface event, EventContext context) {
        return Optional.of(switch (event) {

            case QuoteCreated created ->
                mapCreated(created, context);

            case QuoteApproved approved ->
                mapApproved(approved, context);

            case QuoteRejected rejected ->
                mapRejected(rejected, context);

            case QuoteIssued issued ->
                mapIssued(issued, context);

            default -> throw new IllegalArgumentException(
                    "Unsupported quote event: "
                            + event.eventType());
        });
    }

    private IntegrationEvent buildEvent(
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

    private IntegrationEvent mapCreated(
            QuoteCreated event,
            EventContext context) {
        var payload = new HashMap<String, Object>(Map.ofEntries(
                        Map.entry("businessName", event.businessInformation().name()),
                        Map.entry("businessType", event.businessInformation().businessType().name()),
                        Map.entry("insuredValue", event.insuredValue().amount()),
                        Map.entry("annualPremium", event.annualPremium().amount()),
                        Map.entry("currency", event.annualPremium().currency().getCurrencyCode()),
                        Map.entry("startDate", event.startDate().toString()),
                        Map.entry("expiredAt", event.expiredAt().toString()),
                        Map.entry("status", "OPEN"),
                        Map.entry("reviewStatus", event.reviewStatus().name()),
                        Map.entry("marketId", event.marketId()),
                        Map.entry("marketVersion", event.marketVersion()),
                        Map.entry("createdBy", event.createdBy().toString())));
        var identification = event.businessInformation().identification();
        if (identification != null) {
            payload.put("businessIdType", identification.type().name());
            payload.put("businessIdNumber", identification.number());
        }
        return buildEvent(
                event,
                context,
                "quote.quote.created",
                payload);
    }

    private IntegrationEvent mapApproved(
            QuoteApproved event,
            EventContext context) {
        return buildEvent(
                event,
                context,
                "quote.quote.approved",
                Map.of(
                        "reviewStatus", event.reviewStatus().name(),
                        "reviewedBy", event.approvedBy().toString(),
                        "reviewReason", event.reason()));
    }

    private IntegrationEvent mapRejected(
            QuoteRejected event,
            EventContext context) {
        return buildEvent(
                event,
                context,
                "quote.quote.rejected",
                Map.of(
                        "reviewStatus", event.reviewStatus().name(),
                        "reviewedBy", event.rejectedBy().toString(),
                        "reviewReason", event.reason()));
    }

    private IntegrationEvent mapIssued(
            QuoteIssued event,
            EventContext context) {
        return buildEvent(
                event,
                context,
                "quote.quote.issued",
                Map.of(
                        "policyId", event.policyId().toString(),
                        "status", event.status().name()));
    }
}
