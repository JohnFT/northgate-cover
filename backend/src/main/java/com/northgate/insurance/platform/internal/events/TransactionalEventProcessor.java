package com.northgate.insurance.platform.internal.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.EventContext;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.shared.messaging.OutboxRepositoryInterface;

/**
 * Appends the audit record of every domain event and the outbox record of
 * every integration event in the caller's transaction.
 *
 * <p>
 * Event sequences and version event counts (ADR 0004) are assigned per
 * (aggregate, aggregate version) and count only domain events that actually
 * produce an integration event: audit-only events never open a sequence gap.
 * Each domain event is mapped exactly once; the count is attached afterwards
 * with {@link IntegrationEvent#withVersionEventCount(int)}, which keeps the
 * event id and payload produced by the mapper.
 *
 * <p>
 * Every integration event of one aggregate version must be processed in the
 * same call. A later call for the same aggregate version would restart the
 * sequence at 1 and is rejected by the outbox unique constraint.
 */
public class TransactionalEventProcessor
        implements EventProcessorInterface {

    private final AuditRepositoryInterface auditRepository;
    private final OutboxRepositoryInterface outboxRepository;

    public TransactionalEventProcessor(
            AuditRepositoryInterface auditRepository,
            OutboxRepositoryInterface outboxRepository) {
        this.auditRepository = Objects.requireNonNull(auditRepository);

        this.outboxRepository = Objects.requireNonNull(outboxRepository);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void process(
            List<DomainEventInterface> events,
            EventProcessingContext context,
            AuditEventMapperInterface auditMapper,
            IntegrationEventMapperInterface integrationMapper) {

        Objects.requireNonNull(events);
        Objects.requireNonNull(context);
        Objects.requireNonNull(auditMapper);
        Objects.requireNonNull(integrationMapper);

        if (events.isEmpty()) {
            return;
        }

        List<AuditEvent> auditEvents = new ArrayList<>();

        List<MappedEvent> mapped = new ArrayList<>();

        Map<AggregateVersionKey, Integer> counts = new HashMap<>();

        for (DomainEventInterface event : events) {

            AuditEvent auditEvent = auditMapper.map(event);

            auditEvents.add(auditEvent);

            AggregateVersionKey key = new AggregateVersionKey(
                    event.aggregateId(),
                    event.aggregateVersion());

            int candidateSequence = counts.getOrDefault(key, 0) + 1;

            EventContext eventContext = new EventContext(
                    context.correlationId(),
                    context.causationId(),
                    candidateSequence);

            integrationMapper
                    .map(event, eventContext)
                    .ifPresent(integrationEvent -> {
                        requireConsistentPosition(event, integrationEvent, candidateSequence);
                        counts.put(key, candidateSequence);
                        mapped.add(new MappedEvent(key, integrationEvent));
                    });
        }

        this.auditRepository.appendAll(auditEvents);

        if (mapped.isEmpty()) {
            return;
        }

        List<IntegrationEvent> integrationEvents = mapped.stream()
                .map(entry -> seal(entry.event(), counts.get(entry.key())))
                .toList();

        this.outboxRepository.appendAll(integrationEvents);
    }

    private static IntegrationEvent seal(IntegrationEvent event, int versionEventCount) {
        if (event.schemaVersion() < IntegrationEvent.COUNTED_SCHEMA_VERSION) {
            return event;
        }

        return event.withVersionEventCount(versionEventCount);
    }

    private static void requireConsistentPosition(
            DomainEventInterface source,
            IntegrationEvent event,
            int expectedSequence) {

        if (!source.aggregateId().equals(event.aggregateId())
                || source.aggregateVersion() != event.aggregateVersion()
                || event.eventSequence() != expectedSequence) {
            throw new IllegalStateException(
                    "Integration event " + event.eventId()
                            + " does not match the aggregate position of domain event "
                            + source.eventId());
        }
    }

    private record AggregateVersionKey(
            UUID aggregateId,
            long aggregateVersion) {
    }

    private record MappedEvent(
            AggregateVersionKey key,
            IntegrationEvent event) {
    }
}
