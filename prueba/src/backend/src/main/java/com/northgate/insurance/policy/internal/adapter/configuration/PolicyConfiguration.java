package com.northgate.insurance.policy.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.policy.internal.adapter.out.persistence.PolicyNumberGeneratorAdapter;
import com.northgate.insurance.policy.internal.adapter.out.persistence.PolicyRepositoryAdapter;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.CancellationRequestMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyVersionMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.CancellationRequestJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyVersionJpaRepository;
import com.northgate.insurance.policy.internal.application.commands.cancel.CancelPolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.endorse.EndorsePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.issue.IssuePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawEndorsementCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawCancellationCommandHandler;
import com.northgate.insurance.policy.internal.application.events.PolicyAuditEventMapper;
import com.northgate.insurance.policy.internal.application.events.PolicyIntegrationEventMapper;
import com.northgate.insurance.policy.internal.application.ports.PolicyNumberGeneratorInterface;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.application.services.PremiumMovementService;
import com.northgate.insurance.policy.internal.domain.services.PremiumReconciliationService;
import com.northgate.insurance.policy.internal.domain.services.PremiumTimelineService;
import com.northgate.insurance.policy.internal.domain.services.ProrationService;
import com.northgate.insurance.quotation.api.interfaces.QuotationServiceInterface;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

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

    @Bean
    PolicyAuditEventMapper policyAuditEventMapper() {

        return new PolicyAuditEventMapper();
    }

    @Bean
    PolicyIntegrationEventMapper policyIntegrationEventMapper(
            JsonSerializerInterface jsonSerializer) {

        return new PolicyIntegrationEventMapper(
                jsonSerializer);
    }

    @Bean
    EndorsePolicyCommandHandler endorsePolicyCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            RatingServiceInterface ratingService,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new EndorsePolicyCommandHandler(
                authorizationService,
                policyRepository,
                ratingService,
                premiumMovementService,
                premiumReconciliationService,
                ledgerService,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    CancelPolicyCommandHandler cancelPolicyCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new CancelPolicyCommandHandler(
                authorizationService,
                policyRepository,
                premiumMovementService,
                premiumReconciliationService,
                ledgerService,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    WithdrawEndorsementCommandHandler withdrawEndorsementCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new WithdrawEndorsementCommandHandler(
                authorizationService,
                policyRepository,
                premiumMovementService,
                premiumReconciliationService,
                ledgerService,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    WithdrawCancellationCommandHandler withdrawCancellationCommandHandler(
            AuthorizationServiceInterface authorizationService,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            PremiumReconciliationService premiumReconciliationService,
            LedgerServiceInterface ledgerService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new WithdrawCancellationCommandHandler(
                authorizationService,
                policyRepository,
                premiumMovementService,
                premiumReconciliationService,
                ledgerService,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    IssuePolicyCommandHandler issuePolicyCommandHandler(
            AuthorizationServiceInterface authorizationService,
            QuotationServiceInterface quotationService,
            MarketConfigurationProviderInterface marketConfigurationProvider,
            PolicyNumberGeneratorInterface policyNumberGenerator,
            PolicyRepositoryInterface policyRepository,
            PremiumMovementService premiumMovementService,
            EventProcessorInterface eventProcessor,
            PolicyAuditEventMapper auditEventMapper,
            PolicyIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new IssuePolicyCommandHandler(
                authorizationService,
                quotationService,
                marketConfigurationProvider,
                policyNumberGenerator,
                policyRepository,
                premiumMovementService,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }
}