package com.northgate.insurance.quotation.internal.adapter.out.persistence.entities.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.northgate.insurance.quotation.internal.adapter.out.persistence.entities.QuoteEntity;

public interface QuoteJpaRepository extends Repository<QuoteEntity, UUID> {

    Optional<QuoteEntity> findById(UUID id);

    boolean existsById(UUID id);

}