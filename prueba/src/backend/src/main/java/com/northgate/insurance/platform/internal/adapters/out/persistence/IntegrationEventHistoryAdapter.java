package com.northgate.insurance.platform.internal.adapters.out.persistence;

import java.util.List;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.platform.api.interfaces.IntegrationEventHistoryInterface;
import com.northgate.insurance.platform.api.models.outbox.EventHistoryPosition;
import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.OutboxMessageEntity;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxJpaRepository;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Keyset pagination over {@code write_model.outbox_messages}. */
public class IntegrationEventHistoryAdapter implements IntegrationEventHistoryInterface {

    public static final int MAX_LIMIT = 1_000;

    private final OutboxJpaRepository repository;

    public IntegrationEventHistoryAdapter(OutboxJpaRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true)
    public List<IntegrationEvent> readAfter(EventHistoryPosition after, int limit) {

        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limit must be between 1 and " + MAX_LIMIT);
        }

        List<OutboxMessageEntity> rows = after == null
                ? repository.findHistoryFirst(limit)
                : repository.findHistoryAfter(after.occurredAt(), after.eventId(), limit);

        return rows.stream().map(OutboxMessageEntity::toIntegrationEvent).toList();
    }
}
