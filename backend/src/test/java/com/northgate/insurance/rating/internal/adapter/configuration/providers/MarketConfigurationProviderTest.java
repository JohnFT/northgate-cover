package com.northgate.insurance.rating.internal.adapter.configuration.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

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
