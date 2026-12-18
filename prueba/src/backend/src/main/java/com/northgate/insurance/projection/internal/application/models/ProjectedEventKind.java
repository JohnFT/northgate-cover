package com.northgate.insurance.projection.internal.application.models;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.projection.internal.application.exceptions.UnsupportedIntegrationEventException;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * The integration event contracts the projections consume, exactly as the
 * mappers produce them ({@code QuoteIntegrationEventMapper},
 * {@code PolicyIntegrationEventMapper}).
 *
 * <p>
 * Events are identified by routing key and then checked against the event
 * type. Schema 2 accepts only the canonical event type. Schema 1 also accepts
 * legacy aliases: schema-1 {@code QuoteRejected} events were published with
 * the event type {@code "QuoteCreated"} (a producer defect fixed in schema 2,
 * ADR 0004), so for schema 1 the routing key is the only reliable
 * discriminator. Payload contracts are identical in schemas 1 and 2; only the
 * envelope changed.
 */
public enum ProjectedEventKind {

    QUOTE_CREATED(ProjectionConsumer.QUOTE_SUMMARY, "quote.quote.created",
            "QuoteCreated", Set.of(), Role.LIFECYCLE),

    QUOTE_APPROVED(ProjectionConsumer.QUOTE_SUMMARY, "quote.quote.approved",
            "QuoteApproved", Set.of(), Role.LIFECYCLE),

    QUOTE_REJECTED(ProjectionConsumer.QUOTE_SUMMARY, "quote.quote.rejected",
            "QuoteRejected", Set.of("QuoteCreated"), Role.LIFECYCLE),

    QUOTE_ISSUED(ProjectionConsumer.QUOTE_SUMMARY, "quote.quote.issued",
            "QuoteIssued", Set.of(), Role.LIFECYCLE),

    POLICY_ISSUED(ProjectionConsumer.POLICY_READ_MODEL, "policy.policy.issued",
            "PolicyIssued", Set.of(), Role.LIFECYCLE),

    POLICY_ENDORSED(ProjectionConsumer.POLICY_READ_MODEL, "policy.policy.endorsed",
            "PolicyEndorsed", Set.of(), Role.LIFECYCLE),

    CANCELLATION_SCHEDULED(ProjectionConsumer.POLICY_READ_MODEL, "policy.cancellation.scheduled",
            "CancellationScheduled", Set.of(), Role.LIFECYCLE),

    ENDORSEMENT_WITHDRAWN(ProjectionConsumer.POLICY_READ_MODEL, "policy.endorsement.withdrawn",
            "EndorsementWithdrawn", Set.of(), Role.LIFECYCLE),
    CANCELLATION_WITHDRAWN(ProjectionConsumer.POLICY_READ_MODEL, "policy.cancellation.withdrawn",
            "CancellationWithdrawn", Set.of(), Role.LIFECYCLE),

    PREMIUM_MOVEMENTS_REGISTERED(ProjectionConsumer.POLICY_READ_MODEL, "policy.premium.movements.registered",
            "PolicyPremiumMovementsRegistered", Set.of(), Role.FINANCIAL);

    /** Schema versions of the envelope contracts implemented here. */
    public static final Set<Integer> SUPPORTED_SCHEMA_VERSIONS = Set.of(
            IntegrationEvent.LEGACY_SCHEMA_VERSION,
            IntegrationEvent.COUNTED_SCHEMA_VERSION);

    /**
     * LIFECYCLE events describe the contractual change of a version; FINANCIAL
     * events carry the ledger movements produced by the same command.
     */
    public enum Role {
        LIFECYCLE,
        FINANCIAL
    }

    private final ProjectionConsumer consumer;

    private final String routingKey;

    private final String eventType;

    private final Set<String> legacyEventTypes;

    private final Role role;

    ProjectedEventKind(
            ProjectionConsumer consumer,
            String routingKey,
            String eventType,
            Set<String> legacyEventTypes,
            Role role) {

        this.consumer = consumer;
        this.routingKey = routingKey;
        this.eventType = eventType;
        this.legacyEventTypes = legacyEventTypes;
        this.role = role;
    }

    public String eventType() {
        return eventType;
    }

    public ProjectionConsumer consumer() {
        return consumer;
    }

    public String routingKey() {
        return routingKey;
    }

    public Role role() {
        return role;
    }

    public boolean isLifecycle() {
        return role == Role.LIFECYCLE;
    }

    /**
     * Resolves and validates an event for a consumer.
     *
     * @throws UnsupportedIntegrationEventException when the event is not a
     *                                              supported contract of the
     *                                              consumer's aggregate
     */
    public static ProjectedEventKind resolve(
            ProjectionConsumer consumer,
            IntegrationEvent event) {

        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(event, "Event is required");

        if (!consumer.acceptsAggregateType(event.aggregateType())) {
            throw new UnsupportedIntegrationEventException(
                    "Consumer " + consumer.consumerName()
                            + " does not project aggregate type " + event.aggregateType());
        }

        ProjectedEventKind kind = Arrays.stream(values())
                .filter(candidate -> candidate.consumer == consumer)
                .filter(candidate -> candidate.routingKey.equals(event.routingKey()))
                .findFirst()
                .orElseThrow(() -> new UnsupportedIntegrationEventException(
                        "Unsupported routing key " + event.routingKey()
                                + " for consumer " + consumer.consumerName()));

        if (!SUPPORTED_SCHEMA_VERSIONS.contains(event.schemaVersion())) {
            throw new UnsupportedIntegrationEventException(
                    "Unsupported schema version " + event.schemaVersion()
                            + " of " + event.routingKey());
        }

        boolean acceptedType = kind.eventType.equals(event.eventType())
                || (event.schemaVersion() == IntegrationEvent.LEGACY_SCHEMA_VERSION
                        && kind.legacyEventTypes.contains(event.eventType()));

        if (!acceptedType) {
            throw new UnsupportedIntegrationEventException(
                    "Event type " + event.eventType()
                            + " does not match routing key " + event.routingKey()
                            + " in schema " + event.schemaVersion());
        }

        if (!event.isSealed()) {
            throw new UnsupportedIntegrationEventException(
                    "Schema " + event.schemaVersion() + " event " + event.eventId()
                            + " does not declare its version event count");
        }

        return kind;
    }
}
