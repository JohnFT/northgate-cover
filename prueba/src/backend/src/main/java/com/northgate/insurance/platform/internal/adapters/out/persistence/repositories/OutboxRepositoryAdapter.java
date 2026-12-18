package com.northgate.insurance.platform.internal.adapters.out.persistence.repositories;

import java.util.List;
import java.util.Objects;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.OutboxMessageEntity;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.OutboxRepositoryInterface;

import jakarta.persistence.EntityManager;

public class OutboxRepositoryAdapter implements OutboxRepositoryInterface {

    private final EntityManager entityManager;

    public OutboxRepositoryAdapter(EntityManager entityManager) {
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(IntegrationEvent event) {
        Objects.requireNonNull(event);
        var entity = new OutboxMessageEntity(event);
        entityManager.persist(entity);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void appendAll(List<IntegrationEvent> events) {
        Objects.requireNonNull(events);
        events.forEach(this::append);
    }

}
