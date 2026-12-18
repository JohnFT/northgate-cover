package com.northgate.insurance.rating.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.internal.adapter.configuration.providers.MarketConfigurationProvider;
import com.northgate.insurance.rating.internal.adapter.out.persistence.MarketConfigurationRepositoryAdapter;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketConfigurationJpaRepository;
import com.northgate.insurance.rating.internal.adapter.out.persistence.mappers.MarketConfigurationMapper;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.rating.internal.domain.services.RatingService;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MarketProperties.class)
public class RatingConfiguration {
    @Bean
    MarketConfigurationProviderInterface marketConfiguration(MarketProperties properties,
            MarketConfigurationRepositoryInterface repository,
            com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface activations,
            Clock clock) {
        return new MarketConfigurationProvider(properties.defaultCurrency(), repository, activations, clock);
    }

    @Bean
    com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface marketActivations(
            com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketActivationJpaRepository repository) {
        return new com.northgate.insurance.rating.internal.adapter.out.persistence.MarketActivationRepositoryAdapter(
                repository);
    }

    @Bean
    com.northgate.insurance.rating.internal.application.services.MarketAdministrationService marketAdministration(
            MarketConfigurationRepositoryInterface repository,
            com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface activations,
            Clock clock) {
        return new com.northgate.insurance.rating.internal.application.services.MarketAdministrationService(
                repository, activations, clock);
    }

    @Bean
    RatingService ratingService(
            MarketConfigurationProviderInterface provider) {

        return new RatingService(provider);
    }

    @Bean
    MarketConfigurationMapper marketConfigurationMapper(ObjectMapper objectMapper) {
        return new MarketConfigurationMapper(objectMapper);
    }

    @Bean
    MarketConfigurationRepositoryInterface marketConfigurationRepositoryInterface(
            MarketConfigurationJpaRepository repository,
            MarketConfigurationMapper mapper,
            EntityManager entityManager,
            Clock clock) {

        return new MarketConfigurationRepositoryAdapter(repository, mapper, entityManager, clock);

    }




}
