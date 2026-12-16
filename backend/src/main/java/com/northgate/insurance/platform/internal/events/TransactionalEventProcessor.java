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

        List<IntegrationEvent> integrationEvents = new ArrayList<>();

        Map<AggregateVersionKey, Integer> sequences = new HashMap<>();

        for (DomainEventInterface event : events) {

            AuditEvent auditEvent = auditMapper.map(event);

            AggregateVersionKey key = new AggregateVersionKey(
                    auditEvent.aggregateType(),
                    event.aggregateId(),
                    event.aggregateVersion());

            int sequence = sequences.merge(
                    key,
                    1,
                    Integer::sum);

            EventContext eventContext = new EventContext(
                    context.correlationId(),
                    context.causationId(),
                    sequence);

            auditEvents.add(auditEvent);

            integrationMapper
                    .map(event, eventContext)
                    .ifPresent(integrationEvents::add);
        }

        this.auditRepository.appendAll(auditEvents);

        if (!integrationEvents.isEmpty()) {
            this.outboxRepository.appendAll(integrationEvents);
        }
    }

    private record AggregateVersionKey(
            String aggregateType,
            UUID aggregateId,
            long aggregateVersion) {
    }
}