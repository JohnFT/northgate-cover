package com.northgate.insurance.policy.internal.adapter.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.policy.internal.adapter.out.persistence.PolicyNumberGeneratorAdapter;
import com.northgate.insurance.policy.internal.adapter.out.persistence.PolicyRepositoryAdapter;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.CancellationRequestMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyVersionMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.CancellationRequestJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyVersionJpaRepository;
import com.northgate.insurance.policy.internal.application.ports.PolicyNumberGeneratorInterface;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.application.services.PremiumMovementService;
import com.northgate.insurance.policy.internal.domain.services.PremiumReconciliationService;
import com.northgate.insurance.policy.internal.domain.services.PremiumTimelineService;
import com.northgate.insurance.policy.internal.domain.services.ProrationService;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;

import jakarta.persistence.EntityManager;

@Configuration(proxyBeanMethods = false)
class PolicyConfiguration {

    // Domain services

    @Bean
    ProrationService prorationService() {

        return new ProrationService();
    }

    @Bean
    PremiumTimelineService premiumTimelineService(
            ProrationService prorationService) {

        return new PremiumTimelineService(
                prorationService);
    }

    // Application services

    @Bean
    PremiumMovementService premiumMovementService(
            PremiumTimelineService premiumTimelineService,
            LedgerServiceInterface ledgerService) {

        return new PremiumMovementService(
                premiumTimelineService,
                ledgerService);
    }

    @Bean
    PremiumReconciliationService premiumReconciliationService(
            PremiumTimelineService premiumTimelineService,
            LedgerServiceInterface ledgerService) {

        return new PremiumReconciliationService(
                premiumTimelineService,
                ledgerService);
    }

    // Persistence mappers

    @Bean
    PolicyVersionMapper policyVersionMapper() {

        return new PolicyVersionMapper();
    }

    @Bean
    CancellationRequestMapper cancellationRequestMapper() {

        return new CancellationRequestMapper();
    }

    @Bean
    PolicyMapper policyMapper(
            PolicyVersionMapper policyVersionMapper,
            CancellationRequestMapper cancellationRequestMapper,
            MarketConfigurationProviderInterface marketConfigurationProvider) {

        return new PolicyMapper(
                policyVersionMapper,
                cancellationRequestMapper,
                marketConfigurationProvider);
    }

    // Persistence adapters

    @Bean
    PolicyRepositoryInterface policyRepository(
            PolicyJpaRepository policyJpaRepository,
            PolicyVersionJpaRepository policyVersionJpaRepository,
            CancellationRequestJpaRepository cancellationRequestJpaRepository,
            PolicyMapper policyMapper,
            PolicyVersionMapper policyVersionMapper,
            CancellationRequestMapper cancellationRequestMapper,
            EntityManager entityManager) {

        return new PolicyRepositoryAdapter(
                policyJpaRepository,
                policyVersionJpaRepository,
                cancellationRequestJpaRepository,
                policyMapper,
                policyVersionMapper,
                cancellationRequestMapper,
                entityManager);
    }

    @Bean
    PolicyNumberGeneratorInterface policyNumberGenerator(
            JdbcTemplate jdbcTemplate) {

        return new PolicyNumberGeneratorAdapter(
                jdbcTemplate);
    }
}