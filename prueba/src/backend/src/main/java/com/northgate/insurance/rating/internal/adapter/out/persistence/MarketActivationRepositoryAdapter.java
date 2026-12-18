package com.northgate.insurance.rating.internal.adapter.out.persistence;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketActivationEntity;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketActivationJpaRepository;
import com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface;
import com.northgate.insurance.rating.internal.domain.models.MarketActivation;

public class MarketActivationRepositoryAdapter implements MarketActivationRepositoryInterface {

    private final MarketActivationJpaRepository repository;

    public MarketActivationRepositoryAdapter(MarketActivationJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MarketActivation> findInForce(Currency currency, Instant at) {
        return repository.findInForce(currency.getCurrencyCode(), at).map(MarketActivationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarketActivation> findAllInForce(Instant at) {
        return repository.findAllInForce(at).stream().map(MarketActivationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarketActivation> findAll() {
        return repository.findAllOrdered().stream().map(MarketActivationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MarketActivation> findById(UUID id) {
        return repository.findById(id).map(MarketActivationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockCurrency(Currency currency) {
        repository.advisoryLock("market_activation:" + currency.getCurrencyCode());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<MarketActivation> findOverlapping(Currency currency, Instant from, Instant to, UUID excluded) {
        return repository.findOverlapping(currency.getCurrencyCode(), from, to, excluded).stream()
                .map(MarketActivationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void insert(MarketActivation a) {
        repository.saveAndFlush(new MarketActivationEntity(a.id(), a.configurationId().marketId(),
                a.configurationId().version(), a.currency().getCurrencyCode(), a.validFrom(), a.validTo(),
                a.createdBy(), a.createdAt(), a.endedBy(), a.endedAt()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void updateEnd(MarketActivation a) {
        var entity = repository.findById(a.id()).orElseThrow();
        entity.end(a.validTo(), a.endedBy(), a.endedAt());
        repository.flush();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void delete(UUID id) {
        repository.deleteById(id);
        repository.flush();
    }

    private static MarketActivation toDomain(MarketActivationEntity e) {
        return new MarketActivation(e.getId(), new MarketConfigurationId(e.getMarketId(), e.getVersion()),
                Currency.getInstance(e.getCurrency().trim()), e.getValidFrom(), e.getValidTo(), e.getCreatedBy(),
                e.getCreatedAt(), e.getEndedBy(), e.getEndedAt());
    }
}
