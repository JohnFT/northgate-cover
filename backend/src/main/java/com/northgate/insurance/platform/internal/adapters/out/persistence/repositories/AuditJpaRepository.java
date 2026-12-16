package com.northgate.insurance.platform.internal.adapters.out.persistence.repositories;

import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.AuditEventEntity;

public interface AuditJpaRepository
        extends Repository<AuditEventEntity, UUID> {
    boolean existsById(UUID eventId);

}
