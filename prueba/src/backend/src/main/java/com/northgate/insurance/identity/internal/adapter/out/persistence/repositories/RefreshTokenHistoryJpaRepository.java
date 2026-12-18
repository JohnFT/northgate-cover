package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.RefreshTokenHistoryEntity;

public interface RefreshTokenHistoryJpaRepository
        extends Repository<RefreshTokenHistoryEntity, String> {

    Optional<RefreshTokenHistoryEntity> findById(
            String tokenHash);

    boolean existsById(String tokenHash);
}