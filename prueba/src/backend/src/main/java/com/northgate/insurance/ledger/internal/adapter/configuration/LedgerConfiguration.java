package com.northgate.insurance.ledger.internal.adapter.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.ledger.internal.adapter.out.persistence.PremiumMovementRepositoryAdapter;
import com.northgate.insurance.ledger.internal.adapter.out.persistence.mappers.PremiumMovementMapper;
import com.northgate.insurance.ledger.internal.adapter.out.persistence.repositories.PremiumMovementJpaRepository;
import com.northgate.insurance.ledger.internal.application.ports.PremiumMovementRepositoryInterface;
import com.northgate.insurance.ledger.internal.application.services.LedgerService;

import jakarta.persistence.EntityManager;

@Configuration(proxyBeanMethods = false)
class LedgerConfiguration {

    @Bean
    PremiumMovementMapper premiumMovementMapper() {

        return new PremiumMovementMapper();
    }

    @Bean
    PremiumMovementRepositoryInterface premiumMovementRepository(
            PremiumMovementJpaRepository repository,
            PremiumMovementMapper mapper,
            EntityManager entityManager) {

        return new PremiumMovementRepositoryAdapter(
                repository,
                mapper,
                entityManager);
    }

    @Bean
    LedgerServiceInterface ledgerService(
            PremiumMovementRepositoryInterface repository) {

        return new LedgerService(repository);
    }
}