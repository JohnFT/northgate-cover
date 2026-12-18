package com.northgate.insurance.projection.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.ledger.api.models.MovementType;
import com.northgate.insurance.policy.internal.application.events.PolicyIntegrationEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyPremiumMovementsRegistered;
import com.northgate.insurance.policy.internal.domain.events.CancellationScheduled;
import com.northgate.insurance.policy.internal.domain.events.CancellationWithdrawn;
import com.northgate.insurance.policy.internal.domain.events.PolicyEndorsed;
import com.northgate.insurance.policy.internal.domain.events.PolicyIssued;
import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.policy.internal.domain.valuobjects.CancellationId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.quotation.internal.domain.aggregates.QuoteIntegrationEventMapper;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.events.QuoteApproved;
import com.northgate.insurance.quotation.internal.domain.events.QuoteCreated;
import com.northgate.insurance.quotation.internal.domain.events.QuoteIssued;
import com.northgate.insurance.quotation.internal.domain.events.QuoteRejected;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;
import com.northgate.insurance.user.api.models.UserId;

import tools.jackson.databind.json.JsonMapper;

/**
 * Builds integration events with the production mappers
 * ({@link QuoteIntegrationEventMapper}, {@link PolicyIntegrationEventMapper})
 * from real domain events, so the projection is tested against the payloads
 * the producers actually write, not against hand-written JSON.
 */
public final class IntegrationEventFixtures {

    public static final Currency EUR = Currency.getInstance("EUR");

    public static final UserId ACTOR = UserId.of("0b0c9f4e-8a55-4d2b-9a8e-1d6a6f2b9c01");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final JsonSerializerInterface SERIALIZER = JSON::writeValueAsString;

    private static final QuoteIntegrationEventMapper QUOTE_MAPPER = new QuoteIntegrationEventMapper(SERIALIZER);

    private static final PolicyIntegrationEventMapper POLICY_MAPPER = new PolicyIntegrationEventMapper(SERIALIZER);

    private IntegrationEventFixtures() {
    }

    public static Money eur(String amount) {
        return new Money(new BigDecimal(amount), EUR);
    }

    /**
     * Maps like the transactional event processor: production mapper, then the
     * version event count of the producing transaction (schema 2).
     */
    static IntegrationEvent map(IntegrationEventMapperInterface mapper, DomainEventInterface event, int sequence,
            int versionEventCount) {
        var context = new EventContext(UUID.randomUUID(), UUID.randomUUID(), sequence);
        return mapper.map(event, context).orElseThrow().withVersionEventCount(versionEventCount);
    }

    /**
     * The same event as a schema-1 producer wrote it before ADR 0004: no
     * version event count, aggregate type "Quote" for quotes and, for quote
     * rejections, the defective event type "QuoteCreated".
     */
    public static IntegrationEvent asLegacySchema1(IntegrationEvent event) {
        String aggregateType = "QUOTE".equals(event.aggregateType()) ? "Quote" : event.aggregateType();
        String eventType = "QuoteRejected".equals(event.eventType()) ? "QuoteCreated" : event.eventType();

        return new IntegrationEvent(event.eventId(), eventType, IntegrationEvent.LEGACY_SCHEMA_VERSION,
                aggregateType, event.aggregateId(), event.aggregateVersion(), event.eventSequence(), null,
                event.occurredAt(), event.correlationId(), event.causationId(), event.routingKey(),
                event.payload());
    }

    /** Same envelope with another event id: a different event in the same slot. */
    public static IntegrationEvent withNewEventId(IntegrationEvent event) {
        return new IntegrationEvent(UUID.randomUUID(), event.eventType(), event.schemaVersion(),
                event.aggregateType(), event.aggregateId(), event.aggregateVersion(), event.eventSequence(),
                event.versionEventCount(), event.occurredAt(), event.correlationId(), event.causationId(),
                event.routingKey(), event.payload());
    }

    public static IntegrationEvent withPayload(IntegrationEvent event, String payload) {
        return new IntegrationEvent(event.eventId(), event.eventType(), event.schemaVersion(),
                event.aggregateType(), event.aggregateId(), event.aggregateVersion(), event.eventSequence(),
                event.versionEventCount(), event.occurredAt(), event.correlationId(), event.causationId(),
                event.routingKey(), payload);
    }

    public static IntegrationEvent withVersion(IntegrationEvent event, long version, int sequence) {
        return new IntegrationEvent(UUID.randomUUID(), event.eventType(), event.schemaVersion(),
                event.aggregateType(), event.aggregateId(), version, sequence,
                event.versionEventCount() == null ? null : Math.max(sequence, event.versionEventCount()),
                event.occurredAt(), event.correlationId(), event.causationId(), event.routingKey(),
                event.payload());
    }

    // Quotes

    public static final class QuoteStream {

        private final UUID quoteId = UUID.randomUUID();

        public UUID quoteId() {
            return quoteId;
        }

        public IntegrationEvent created(Instant createdAt, Instant expiresAt, ReviewStatus reviewStatus,
                String businessName) {
            return map(QUOTE_MAPPER, new QuoteCreated(UUID.randomUUID(), quoteId, 1, createdAt,
                    new com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation(
                            businessName, BusinessType.RESTAURANT),
                    InsuredValue.of(new BigDecimal("600000.00"), EUR),
                    eur("21000.00"),
                    LocalDate.parse("2027-02-01"),
                    expiresAt,
                    reviewStatus,
                    "EXERCISE_EUR",
                    1,
                    ACTOR,
                    "Quote requested"), 1, 1);
        }

        public IntegrationEvent approved(long version, Instant at) {
            return map(QUOTE_MAPPER, new QuoteApproved(UUID.randomUUID(), quoteId, version, at, ACTOR, "OK"), 1, 1);
        }

        public IntegrationEvent rejected(long version, Instant at) {
            return map(QUOTE_MAPPER, new QuoteRejected(UUID.randomUUID(), quoteId, version, at, ACTOR, "No"), 1, 1);
        }

        public IntegrationEvent issued(long version, Instant at, UUID policyId) {
            return map(QUOTE_MAPPER,
                    new QuoteIssued(UUID.randomUUID(), quoteId, version, at, policyId, ACTOR, "Issued"), 1, 1);
        }
    }

    // Policies

    /** One complete policy aggregate version: lifecycle event (seq 1) and movements event (seq 2). */
    public record PolicyVersionEvents(IntegrationEvent lifecycle, IntegrationEvent movements,
            List<MovementInformation> movementInformation) {

        public List<IntegrationEvent> inOrder() {
            return List.of(lifecycle, movements);
        }

        public List<IntegrationEvent> reversed() {
            return List.of(movements, lifecycle);
        }
    }

    public static final class PolicyStream {

        private final UUID policyId = UUID.randomUUID();

        private final UUID quoteId = UUID.randomUUID();

        private final LocalDate startDate;

        private final String policyNumber;

        private final String businessName;

        private final List<MovementInformation> movements = new ArrayList<>();

        public PolicyStream(LocalDate startDate, String policyNumber) {
            this(startDate, policyNumber, "Trattoria Roma");
        }

        public PolicyStream(LocalDate startDate, String policyNumber, String businessName) {
            this.startDate = startDate;
            this.policyNumber = policyNumber;
            this.businessName = businessName;
        }

        public UUID policyId() {
            return policyId;
        }

        public UUID quoteId() {
            return quoteId;
        }

        public LocalDate startDate() {
            return startDate;
        }

        public LocalDate endDate() {
            return startDate.plusYears(1).minusDays(1);
        }

        public PolicyVersionEvents issue(Instant at, String insuredValue, String annualPremium) {
            var issued = new PolicyIssued(UUID.randomUUID(), policyId, 1, at, quoteId,
                    PolicyNumber.of(policyNumber),
                    new BusinessInformation(businessName, BusinessType.RESTAURANT),
                    InsuredValue.of(new BigDecimal(insuredValue), EUR),
                    eur(annualPremium),
                    startDate,
                    endDate(),
                    new MarketConfigurationId("EXERCISE_EUR", 1),
                    ACTOR,
                    "Policy issued");

            return version(issued, 1, at, List.of(movement(MovementType.ISSUE, annualPremium, startDate, at,
                    1L, null, null, 1)));
        }

        public PolicyVersionEvents endorse(long aggregateVersion, Instant at, long versionNumber,
                long previousVersionNumber, LocalDate effectiveDate, String previousInsured, String newInsured,
                String previousPremium, String newPremium, String movementAmount) {

            var endorsed = new PolicyEndorsed(UUID.randomUUID(), policyId, aggregateVersion, at, versionNumber,
                    previousVersionNumber,
                    InsuredValue.of(new BigDecimal(previousInsured), EUR),
                    InsuredValue.of(new BigDecimal(newInsured), EUR),
                    eur(previousPremium),
                    eur(newPremium),
                    effectiveDate,
                    ACTOR,
                    "Insured value change");

            return version(endorsed, aggregateVersion, at, List.of(movement(MovementType.ENDORSEMENT,
                    movementAmount, effectiveDate, at, versionNumber, null, null, aggregateVersion)));
        }

        public PolicyVersionEvents cancel(long aggregateVersion, Instant at, UUID cancellationId,
                LocalDate effectiveDate, String refund) {

            var scheduled = new CancellationScheduled(UUID.randomUUID(), policyId, aggregateVersion, at,
                    new CancellationId(cancellationId), effectiveDate, ACTOR, "Customer request");

            return version(scheduled, aggregateVersion, at, List.of(movement(MovementType.CANCELLATION, refund,
                    effectiveDate, at, null, cancellationId, null, aggregateVersion)));
        }

        public PolicyVersionEvents withdraw(long aggregateVersion, Instant at, UUID cancellationId,
                LocalDate effectiveDate) {

            MovementInformation original = movements.stream()
                    .filter(m -> m.type() == MovementType.CANCELLATION && cancellationId.equals(m.cancellationId()))
                    .findFirst()
                    .orElseThrow();

            var withdrawn = new CancellationWithdrawn(UUID.randomUUID(), policyId, aggregateVersion, at,
                    new CancellationId(cancellationId), effectiveDate, ACTOR, "Customer changed mind");

            return version(withdrawn, aggregateVersion, at, List.of(movement(MovementType.CANCELLATION_REVERSAL,
                    original.amount().negate().amount().toPlainString(), original.effectiveDate(), at, null,
                    cancellationId, original.movementId(), aggregateVersion)));
        }

        private MovementInformation movement(MovementType type, String amount, LocalDate effectiveDate,
                Instant at, Long versionNumber, UUID cancellationId, UUID relatedMovementId, long aggregateVersion) {

            var movement = new MovementInformation(UUID.randomUUID(), policyId, type, eur(amount), effectiveDate, at,
                    ACTOR, type.name().toLowerCase(), versionNumber, cancellationId, relatedMovementId,
                    aggregateVersion);
            movements.add(movement);
            return movement;
        }

        private PolicyVersionEvents version(DomainEventInterface lifecycle, long aggregateVersion, Instant at,
                List<MovementInformation> versionMovements) {

            var registered = PolicyPremiumMovementsRegistered.create(policyId, aggregateVersion, at, ACTOR,
                    "Premium movements", versionMovements);

            return new PolicyVersionEvents(
                    map(POLICY_MAPPER, lifecycle, 1, 2),
                    map(POLICY_MAPPER, registered, 2, 2),
                    versionMovements);
        }
    }
}
