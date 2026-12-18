package com.northgate.simple.task.sync;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.entity.Cancellation;
import com.northgate.simple.bean.entity.Movement;
import com.northgate.simple.bean.entity.Policy;
import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.bean.entity.Quote;
import com.northgate.simple.bean.event.EventEnvelope;
import com.northgate.simple.bean.model.Enums.Origin;
import com.northgate.simple.repository.CancellationRepository;
import com.northgate.simple.repository.MovementRepository;
import com.northgate.simple.repository.OutboxRepository;
import com.northgate.simple.repository.PolicyRepository;
import com.northgate.simple.repository.PolicyVersionRepository;
import com.northgate.simple.repository.ProcessedEventRepository;
import com.northgate.simple.repository.QuoteRepository;

import tools.jackson.databind.JsonNode;

/**
 * Applies an event of the main backend to the simple schema, with the same ids
 * (origin CURRENT). Each event is applied once; echoes of events this backend
 * produced are skipped.
 */
@Component
public class ImportCurrentEventTask {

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
    @Transactional
    public boolean execute(EventEnvelope event) {
        if (outbox.contains(event.eventId()) || !processed.record(event.eventId(), event.routingKey(), clock.instant())) {
            return false;
        }
        JsonNode p = event.payload();
        UUID id = event.aggregateId();
        long version = event.aggregateVersion();
        switch (event.routingKey()) {
            case "quote.quote.created" -> {
                quotes.insert(new Quote(id, text(p, "businessName"), text(p, "businessIdType"),
                        text(p, "businessIdNumber"), text(p, "businessType"), decimal(p, "insuredValue"),
                        decimal(p, "annualPremium"), text(p, "currency"), text(p, "marketId"),
                        p.get("marketVersion").asInt(), date(p, "startDate"), "OPEN", text(p, "reviewStatus"), null,
                        null, null, null, event.occurredAt(), uuid(p, "createdBy"), instant(p, "expiredAt"), null,
                        Origin.CURRENT.name()));
                quotes.setVersion(id, version);
            }
            case "quote.quote.approved", "quote.quote.rejected" -> {
                quotes.updateReview(id, text(p, "reviewStatus"), event.occurredAt(), uuid(p, "reviewedBy"),
                        text(p, "reviewReason"));
                quotes.setVersion(id, version);
            }
            case "quote.quote.issued" -> {
                quotes.markIssued(id, uuid(p, "policyId"));
                quotes.setVersion(id, version);
            }
            case "policy.policy.issued" -> {
                var issuedAt = instant(p, "issuedAt");
                policies.insert(new Policy(id, text(p, "policyNumber"), uuid(p, "quoteId"), text(p, "businessName"),
                        text(p, "businessType"), text(p, "currency"), text(p, "marketId"),
                        p.get("marketVersion").asInt(), date(p, "startDate"), date(p, "endDate"), issuedAt,
                        uuid(p, "issuedBy"), text(p, "reason"), Origin.CURRENT.name()));
                versions.insert(new PolicyVersion(id, 1, decimal(p, "insuredValue"), decimal(p, "annualPremium"),
                        date(p, "startDate"), text(p, "reason"), issuedAt, uuid(p, "issuedBy")));
                policies.setVersion(id, version);
            }
            case "policy.policy.endorsed" -> {
                versions.insert(new PolicyVersion(id, p.get("versionNumber").asInt(), decimal(p, "newInsuredValue"),
                        decimal(p, "newAnnualPremium"), date(p, "effectiveDate"), text(p, "reason"),
                        event.occurredAt(), uuid(p, "performedBy")));
                policies.setVersion(id, version);
            }
            case "policy.cancellation.scheduled" -> {
                cancellations.insert(new Cancellation(uuid(p, "cancellationId"), id, date(p, "effectiveDate"),
                        text(p, "reason"), instant(p, "requestedAt"), uuid(p, "requestedBy"), null, null, null));
                policies.setVersion(id, version);
            }
            case "policy.cancellation.withdrawn" -> {
                cancellations.markWithdrawn(uuid(p, "cancellationId"), instant(p, "withdrawnAt"),
                        uuid(p, "withdrawnBy"), text(p, "withdrawalReason"));
                policies.setVersion(id, version);
            }
            case "policy.premium.movements.registered" -> {
                for (JsonNode m : p.get("movements")) {
                    var versionNumber = m.get("policyVersionNumber");
                    movements.insert(new Movement(uuid(m, "movementId"), id, text(m, "type"), decimal(m, "amount"),
                            text(m, "currency"), date(m, "effectiveDate"),
                            versionNumber == null || versionNumber.isNull() ? null : versionNumber.asInt(),
                            uuid(m, "cancellationId"), uuid(m, "relatedMovementId"), text(m, "reason"),
                            instant(m, "createdAt"), uuid(m, "performedBy")));
                }
            }
            default -> {
                LOG.debug("Ignoring event {}", event.routingKey());
                return false;
            }
        }
        return true;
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
