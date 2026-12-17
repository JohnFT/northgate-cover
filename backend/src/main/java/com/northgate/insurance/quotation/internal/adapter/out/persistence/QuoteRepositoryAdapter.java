package com.northgate.insurance.quotation.internal.adapter.out.persistence;

import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.quotation.internal.adapter.out.persistence.entities.repositories.QuoteJpaRepository;
import com.northgate.insurance.quotation.internal.adapter.out.persistence.mappers.QuoteMapper;
import com.northgate.insurance.quotation.internal.application.ports.QuoteRepositoryInterface;
import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;

import jakarta.persistence.EntityManager;

public class QuoteRepositoryAdapter implements QuoteRepositoryInterface {

    private final QuoteJpaRepository repository;
    private final QuoteMapper mapper;
    private final EntityManager entityManager;

    public QuoteRepositoryAdapter(QuoteJpaRepository repository, QuoteMapper mapper, EntityManager entityManager) {
        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Quote> findById(QuoteId id) {
        Objects.requireNonNull(id);
        return repository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existById(QuoteId id) {
        Objects.requireNonNull(id);
        return repository.existsById(id.value());
    }

    @Override
    public void save(Quote quote) {
        Objects.requireNonNull(quote);

        if (quote.isNew()) {
            insert(quote);
            return;
        }

        update(quote);
    }

    private void insert(Quote quote) {

        var entity = mapper.toEntity(quote);

        entityManager.persist(entity);
    }

    private void update(Quote quote) {

        var entity = repository.findById(quote.getId().value())
                .orElseThrow(() -> new ConcurrentModificationException(
                        "Quote no longer exists: " + quote.getId().value()));

        if (entity.getVersion() != quote.getOriginalVersion()) {
            throw new ConcurrentModificationException(
                    "Quote was modified by another transaction: " + quote.getId());
        }

        if (!quote.hasChanges()) {
            return;
        }

        mapper.updateEntity(quote, entity);
    }
}
