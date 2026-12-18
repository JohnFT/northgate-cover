package com.northgate.insurance.rating.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.internal.adapter.configuration.providers.MarketConfigurationProvider;
import com.northgate.insurance.rating.internal.adapter.out.persistence.MarketConfigurationRepositoryAdapter;
import com.northgate.insurance.rating.internal.adapter.out.persistence.entities.MarketConfigurationJpaRepository;
import com.northgate.insurance.rating.internal.adapter.out.persistence.mappers.MarketConfigurationMapper;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.rating.internal.application.services.MarketConfigurationInitializer;
import com.northgate.insurance.rating.internal.domain.services.MarketConfigurationComparator;
import com.northgate.insurance.rating.internal.domain.services.RatingService;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MarketProperties.class)
public class RatingConfiguration {
    @Bean
    MarketConfigurationProviderInterface marketConfiguration(MarketProperties properties,
            MarketConfigurationRepositoryInterface repository) {
        return new MarketConfigurationProvider(properties.defaultCurrency(),
                properties.markets().stream().map(MarketProperties.Market::toDomain).toList(), repository);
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

    @Bean
    MarketConfigurationComparator marketConfigurationComparator() {
        return new MarketConfigurationComparator();
    }

    @Bean
    MarketConfigurationInitializer marketConfigurationInitializer(
            MarketConfigurationProviderInterface provider,
            MarketConfigurationRepositoryInterface repository,
            MarketConfigurationComparator comparator) {
        return new MarketConfigurationInitializer(provider, repository, comparator);
    }

    @Bean
    ApplicationRunner marketConfigurationRunner(
            MarketConfigurationInitializer initializer) {
        return args -> initializer.initialize();
    }

}
