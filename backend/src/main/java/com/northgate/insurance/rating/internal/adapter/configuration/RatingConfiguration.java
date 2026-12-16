package com.northgate.insurance.rating.internal.adapter.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.internal.adapter.configuration.providers.MarketConfigurationProvider;
import com.northgate.insurance.rating.internal.domain.services.RatingService;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MarketProperties.class)
public class RatingConfiguration {
    @Bean
    MarketConfigurationProviderInterface marketConfiguration(MarketProperties properties) {
        return new MarketConfigurationProvider(properties.toDomain());
    }

    @Bean
    RatingService ratingService(MarketConfigurationProvider provider) {
        return new RatingService(provider.getConfiguration());
    }

}
