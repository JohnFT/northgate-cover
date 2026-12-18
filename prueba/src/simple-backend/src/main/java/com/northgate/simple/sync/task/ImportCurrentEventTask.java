package com.northgate.simple.sync.task;

import com.northgate.simple.shared.constants.Enums.Origin;

import com.northgate.simple.ledger.common.entity.Movement;
import com.northgate.simple.ledger.common.repository.MovementRepository;
import com.northgate.simple.policy.common.entity.Cancellation;
import com.northgate.simple.policy.common.entity.Policy;
import com.northgate.simple.policy.common.entity.PolicyVersion;
import com.northgate.simple.policy.common.repository.CancellationRepository;
import com.northgate.simple.policy.common.repository.PolicyRepository;
import com.northgate.simple.policy.common.repository.PolicyVersionRepository;
import com.northgate.simple.quotation.common.entity.Quote;
import com.northgate.simple.quotation.common.repository.QuoteRepository;
import com.northgate.simple.sync.entity.ProcessedEvent;
import com.northgate.simple.sync.interfaces.ImportCurrentEventTaskInterface;
import com.northgate.simple.sync.model.EventEnvelope;
import com.northgate.simple.sync.repository.OutboxRepository;
import com.northgate.simple.sync.repository.ProcessedEventRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;

/**
 * Applies an event of the main backend to the simple schema, with the same ids
 * (origin CURRENT). Each event is applied once; echoes of events this backend
 * produced are skipped.
 */
@Component
public class ImportCurrentEventTask implements ImportCurrentEventTaskInterface {

    private static final Logger LOG = LoggerFactory.getLogger(ImportCurrentEventTask.class);

    private final ProcessedEventRepository processed;
    private final OutboxRepository outbox;
    private final QuoteRepository quotes;
    private final PolicyRepository policies;
    private final PolicyVersionRepository versions;
    private final CancellationRepository cancellations;
    private final MovementRepository movements;
    private final Clock clock;

    public ImportCurrentEventTask(ProcessedEventRepository processed, OutboxRepository outbox,
            QuoteRepository quotes, PolicyRepository policies, PolicyVersionRepository versions,
            CancellationRepository cancellations, MovementRepository movements, Clock clock) {
        this.processed = processed;
        this.outbox = outbox;
        this.quotes = quotes;
        this.policies = policies;
        this.versions = versions;
        this.cancellations = cancellations;
        this.movements = movements;
        this.clock = clock;
    }

    /** @return true when the event changed this schema */
    @Override
    @Transactional
    public boolean execute(EventEnvelope event) {
        if (outbox.existsById(event.eventId()) || processed.existsById(event.eventId())) {
            return false;
        }
        processed.save(new ProcessedEvent(event.eventId(), event.routingKey(), clock.instant()));
        JsonNode p = event.payload();
        UUID id = event.aggregateId();
        long version = event.aggregateVersion();
        switch (event.routingKey()) {
            case "quote.quote.created" -> {
                quotes.save(new Quote(id, text(p, "businessName"), text(p, "businessIdType"),
                        text(p, "businessIdNumber"), text(p, "businessType"), decimal(p, "insuredValue"),
                        decimal(p, "annualPremium"), text(p, "currency"), text(p, "marketId"),
                        p.get("marketVersion").asInt(), date(p, "startDate"), "OPEN", text(p, "reviewStatus"), null,
                        null, null, null, event.occurredAt(), uuid(p, "createdBy"), instant(p, "expiredAt"), null,
                        Origin.CURRENT.name()));
            }
            case "quote.quote.approved", "quote.quote.rejected" -> {
                var quote = quote(id);
                quote.review(text(p, "reviewStatus"), event.occurredAt(), uuid(p, "reviewedBy"),
                        text(p, "reviewReason"));
                quote.syncVersion(version);
            }
            case "quote.quote.issued" -> {
                var quote = quote(id);
                quote.markIssued(uuid(p, "policyId"), event.occurredAt());
                quote.syncVersion(version);
            }
            case "policy.policy.issued" -> {
                var issuedAt = instant(p, "issuedAt");
                policies.save(new Policy(id, text(p, "policyNumber"), uuid(p, "quoteId"), text(p, "businessName"),
                        text(p, "businessType"), text(p, "currency"), text(p, "marketId"),
                        p.get("marketVersion").asInt(), date(p, "startDate"), date(p, "endDate"), issuedAt,
                        uuid(p, "issuedBy"), text(p, "reason"), Origin.CURRENT.name()));
                versions.save(new PolicyVersion(id, 1, decimal(p, "insuredValue"), decimal(p, "annualPremium"),
                        date(p, "startDate"), text(p, "reason"), issuedAt, uuid(p, "issuedBy")).atAggregateVersion(version));
            }
            case "policy.policy.endorsed" -> {
                versions.save(new PolicyVersion(id, p.get("versionNumber").asInt(), decimal(p, "newInsuredValue"),
                        decimal(p, "newAnnualPremium"), date(p, "effectiveDate"), text(p, "reason"),
                        event.occurredAt(), uuid(p, "performedBy")).atAggregateVersion(version));
                policy(id).syncVersion(version);
            }
            case "policy.cancellation.scheduled" -> {
                cancellations.save(new Cancellation(uuid(p, "cancellationId"), id, date(p, "effectiveDate"),
                        text(p, "reason"), instant(p, "requestedAt"), uuid(p, "requestedBy"), null, null, null));
                policy(id).syncVersion(version);
            }
            case "policy.endorsement.withdrawn" -> {
                versions.findById(new com.northgate.simple.policy.common.entity.PolicyVersionId(id, p.get("versionNumber").asInt()))
                        .orElseThrow().withdraw(instant(p, "withdrawnAt"), uuid(p, "withdrawnBy"), text(p, "withdrawalReason"));
                policy(id).syncVersion(version);
            }
            case "policy.cancellation.withdrawn" -> {
                cancellations.findById(uuid(p, "cancellationId")).orElseThrow(() -> missing("cancellation", id))
                        .withdraw(instant(p, "withdrawnAt"), uuid(p, "withdrawnBy"), text(p, "withdrawalReason"));
                policy(id).syncVersion(version);
            }
            case "policy.premium.movements.registered" -> {
                for (JsonNode m : p.get("movements")) {
                    var versionNumber = m.get("policyVersionNumber");
                    movements.save(new Movement(uuid(m, "movementId"), id, text(m, "type"), decimal(m, "amount"),
                            text(m, "currency"), date(m, "effectiveDate"),
                            versionNumber == null || versionNumber.isNull() ? null : versionNumber.asInt(),
                            uuid(m, "cancellationId"), uuid(m, "relatedMovementId"), text(m, "reason"),
                            instant(m, "createdAt"), uuid(m, "performedBy")).atAggregateVersion(version));
                }
            }
            default -> {
                LOG.debug("Ignoring event {}", event.routingKey());
                return false;
            }
        }
        return true;
    }

    private Quote quote(UUID id) {
        return quotes.findById(id).orElseThrow(() -> missing("quote", id));
    }

    private Policy policy(UUID id) {
        return policies.findById(id).orElseThrow(() -> missing("policy", id));
    }

    /** Out of order or missing history: fail so the message is retried and then dead-lettered. */
    private static IllegalStateException missing(String what, UUID id) {
        return new IllegalStateException("Unknown " + what + " " + id);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : UUID.fromString(value);
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        return node.get(field).decimalValue();
    }

    private static LocalDate date(JsonNode node, String field) {
        return LocalDate.parse(text(node, field));
    }

    private static Instant instant(JsonNode node, String field) {
        return Instant.parse(text(node, field));
    }
}
