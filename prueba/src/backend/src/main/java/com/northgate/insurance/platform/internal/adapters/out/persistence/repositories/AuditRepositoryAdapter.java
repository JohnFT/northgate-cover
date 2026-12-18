package com.northgate.insurance.platform.internal.adapters.out.persistence.repositories;

import java.util.List;
import java.util.Objects;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.AuditEventEntity;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;

import jakarta.persistence.EntityManager;

public class AuditRepositoryAdapter
        implements AuditRepositoryInterface {

    private final EntityManager entityManager;

    public AuditRepositoryAdapter(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(AuditEvent event) {

        Objects.requireNonNull(event);

        entityManager.persist(toEntity(event));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void appendAll(List<AuditEvent> events) {

        Objects.requireNonNull(events);

        events.forEach(this::append);
    }

    private AuditEventEntity toEntity(AuditEvent event) {

        return new AuditEventEntity(
                event.eventId(),
                event.aggregateType(),
                event.aggregateId(),
                event.aggregateVersion(),
                event.action(),
                event.performedBy(),
                event.reason(),
                event.occurredAt(),
                event.metadata());
    }
}