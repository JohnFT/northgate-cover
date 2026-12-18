package com.northgate.insurance.quotation.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.quotation.api.interfaces.QuotationServiceInterface;
import com.northgate.insurance.quotation.internal.adapter.out.persistence.QuoteRepositoryAdapter;
import com.northgate.insurance.quotation.internal.adapter.out.persistence.entities.repositories.QuoteJpaRepository;
import com.northgate.insurance.quotation.internal.adapter.out.persistence.mappers.QuoteMapper;
import com.northgate.insurance.quotation.internal.application.commands.approvequote.ApproveQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.createquote.CreateQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.rejectquote.RejectQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.mappers.QuoteAuditEventMapper;
import com.northgate.insurance.quotation.internal.application.ports.QuoteRepositoryInterface;
import com.northgate.insurance.quotation.internal.application.services.QuotationService;
import com.northgate.insurance.quotation.internal.domain.aggregates.QuoteIntegrationEventMapper;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

import jakarta.persistence.EntityManager;

@Configuration(proxyBeanMethods = false)
public class QuotationConfiguration {

    @Bean
    QuoteAuditEventMapper quoteAuditEventMapper() {
        return new QuoteAuditEventMapper();
    }

    @Bean
    QuoteIntegrationEventMapper quoteIntegrationEventMapper(JsonSerializerInterface jsonSerializer) {
        return new QuoteIntegrationEventMapper(jsonSerializer);
    }

    @Bean
    QuoteMapper quoteMapper(
            MarketConfigurationProviderInterface marketConfigurationProvider) {

        return new QuoteMapper(marketConfigurationProvider);
    }

    @Bean
    QuoteRepositoryInterface quoteRepositiry(
            QuoteJpaRepository repository,
            QuoteMapper mapper,
            EntityManager entityManager) {
        return new QuoteRepositoryAdapter(repository, mapper, entityManager);
    }

    @Bean
    CreateQuoteCommandHandler createQuoteCommandHandler(
            AuthorizationServiceInterface authorizationService,
            RatingServiceInterface ratingService,
            MarketConfigurationProviderInterface marketConfigurationProvider,
            QuoteRepositoryInterface quoteRepository,
            EventProcessorInterface eventProcessor,
            QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper,
            Clock clock) {
        return new CreateQuoteCommandHandler(authorizationService, ratingService, marketConfigurationProvider,
                quoteRepository, eventProcessor, auditEventMapper, integrationEventMapper, clock);
    }

    @Bean
    ApproveQuoteCommandHandler approveQuoteCommandHandler(
            AuthorizationServiceInterface authorizationService,
            QuoteRepositoryInterface quoteRepository,
            EventProcessorInterface eventProcessor,
            QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new ApproveQuoteCommandHandler(
                authorizationService,
                quoteRepository,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    RejectQuoteCommandHandler rejectQuoteCommandHandler(
            AuthorizationServiceInterface authorizationService,
            QuoteRepositoryInterface quoteRepository,
            EventProcessorInterface eventProcessor,
            QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        return new RejectQuoteCommandHandler(
                authorizationService,
                quoteRepository,
                eventProcessor,
                auditEventMapper,
                integrationEventMapper,
                clock);
    }

    @Bean
    QuotationServiceInterface quotationService(AuthorizationServiceInterface authorizationService,
            QuoteRepositoryInterface repository,
            EventProcessorInterface eventProcessor,
            QuoteAuditEventMapper auditEventMapper,
            QuoteIntegrationEventMapper integrationEventMapper,
            Clock clock) {
        return new QuotationService(authorizationService, repository, eventProcessor, auditEventMapper,
                integrationEventMapper, clock);
    }
}
