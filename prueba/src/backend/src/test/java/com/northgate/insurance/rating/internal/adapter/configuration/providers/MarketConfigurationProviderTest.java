package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import com.northgate.insurance.rating.internal.adapter.configuration.MarketProperties;
import com.northgate.insurance.rating.internal.domain.services.RatingService;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.exceptions.BusinessException;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;

@DisplayName("Market Configuration Provider")
class MarketConfigurationProviderTest {

    private MarketConfiguration configuration;
    private MarketConfigurationProviderInterface provider;

    @BeforeEach
    void setUp() {
        configuration = new MarketConfiguration(
                new MarketConfigurationId("EXERCISE_EUR", 1),
                1,
                Currency.getInstance("EUR"),
                new BigDecimal("10000"),
                new BigDecimal("2000000"),
                new BigDecimal("150"),
                new BigDecimal("500000"),
                new BigDecimal("1.10"),
                new BigDecimal("500000"),
                Map.of(
                        BusinessType.OFFICE,
                        new BigDecimal("1.20"),

                        BusinessType.RETAIL_SHOP,
                        new BigDecimal("2.10"),

                        BusinessType.RESTAURANT,
                        new BigDecimal("3.40"),

                        BusinessType.WORKSHOP,
                        new BigDecimal("4.50")));

        provider = new MarketConfigurationProvider(
                configuration,
                new UnusedMarketConfigurationRepository());
    }

    /**
     * The current configuration is served from memory; these tests never
     * read historical configurations from the repository.
     */
    private static final class UnusedMarketConfigurationRepository
            implements MarketConfigurationRepositoryInterface {

        @Override
        public Optional<MarketConfiguration> findById(MarketConfigurationId id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void append(MarketConfiguration configuration) {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    void bindsActiveMarketsAndRatesTheirLimits() {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        var properties = new Binder(new MapConfigurationPropertySource(yaml.getObject()))
                .bind("northgate.market", MarketProperties.class).get();
        var active = new MarketConfigurationProvider(properties.defaultCurrency(),
                properties.markets().stream().map(MarketProperties.Market::toDomain).toList(),
                new UnusedMarketConfigurationRepository());
        assertEquals(3, active.availableConfigurations().size());
        assertEquals(configuration.currency(), active.forCurrency(null).currency());
        assertThrows(BusinessException.class, () -> active.forCurrency("GBP"));
        assertThrows(BusinessException.class, () -> active.forCurrency("INVALID"));
        var rating = new RatingService(active);
        var usd = active.forCurrency("USD");
        var cop = active.forCurrency("COP");
        assertEquals(new BigDecimal("2150000"), usd.maximumInsuredValue());
        assertThrows(BusinessException.class, () -> usd.validateInsuredValue(new BigDecimal("10999")));
        assertThrows(BusinessException.class, () -> cop.validateInsuredValue(new BigDecimal("37999999")));
        assertEquals(new BigDecimal("160.00"), rating.calculatePremium(BusinessType.OFFICE,
                InsuredValue.of(new BigDecimal("11000"), usd.currency()), usd).amount());
        assertEquals(new BigDecimal("9900000.00"), rating.calculatePremium(BusinessType.OFFICE,
                InsuredValue.of(new BigDecimal("7500000000"), cop.currency()), cop).amount());
    }

    @Test
    void shouldReturnMarketConfiguration() {
        assertEquals(
                configuration,
                provider.getConfiguration());
    }

    @Test
    void shouldReturnSameConfigurationInstance() {
        assertSame(
                configuration,
                provider.getConfiguration());
    }

    @Test
    void shouldPreserveConfigurationVersion() {
        assertEquals(
                1,
                provider.getConfiguration().version());
    }

    @Test
    void shouldPreserveMarketCurrency() {
        assertEquals(
                Currency.getInstance("EUR"),
                provider.getConfiguration().currency());
    }
}
