package com.northgate.insurance.rating.api.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Market Configuration")
class MarketConfigurationTest {

        private MarketConfiguration configuration;
        private Map<BusinessType, BigDecimal> rates;

        @BeforeEach
        void setUp() {
                rates = new HashMap<>(Map.of(
                                BusinessType.OFFICE, new BigDecimal("1.20"),
                                BusinessType.RETAIL_SHOP, new BigDecimal("2.10"),
                                BusinessType.RESTAURANT, new BigDecimal("3.40"),
                                BusinessType.WORKSHOP, new BigDecimal("4.50")));

                configuration = createConfiguration(rates);
        }

        private MarketConfiguration createConfiguration(
                        Map<BusinessType, BigDecimal> rates) {
                return new MarketConfiguration(
                                new MarketConfigurationId("EXERCISE_EUR", 1),
                                1,
                                Currency.getInstance("EUR"),
                                new BigDecimal("10000"),
                                new BigDecimal("2000000"),
                                new BigDecimal("150"),
                                new BigDecimal("500000"),
                                new BigDecimal("1.10"),
                                new BigDecimal("500000"),
                                rates);
        }

        @Test
        void shouldCreateMarketConfiguration() {
                assertEquals("EXERCISE_EUR", configuration.id().marketId());
                assertEquals(1, configuration.id().version());
                assertEquals(1, configuration.version());
                assertEquals(
                                Currency.getInstance("EUR"),
                                configuration.currency());
        }

        @Test
        void shouldContainInsuredValueLimits() {
                assertEquals(
                                new BigDecimal("10000"),
                                configuration.minimumInsuredValue());

                assertEquals(
                                new BigDecimal("2000000"),
                                configuration.maximumInsuredValue());
        }

        @Test
        void shouldContainMinimumPremium() {
                assertEquals(
                                new BigDecimal("150"),
                                configuration.minimumPremium());
        }

        @Test
        void shouldContainRiskLoadingConfiguration() {
                assertEquals(
                                new BigDecimal("500000"),
                                configuration.riskLoadingThreshold());

                assertEquals(
                                new BigDecimal("1.10"),
                                configuration.riskLoadingFactor());
        }

        @Test
        void shouldContainManualReviewThreshold() {
                assertEquals(
                                new BigDecimal("500000"),
                                configuration.manualReviewThreshold());
        }

        @ParameterizedTest
        @CsvSource({
                        "OFFICE, 1.20",
                        "RETAIL_SHOP, 2.10",
                        "RESTAURANT, 3.40",
                        "WORKSHOP, 4.50"
        })
        void shouldReturnRateForBusinessType(
                        BusinessType businessType,
                        String expectedRate) {
                BigDecimal result = configuration.rateFor(businessType);

                assertEquals(new BigDecimal(expectedRate), result);
        }

        @Test
        void shouldRejectMissingBusinessTypeRate() {
                rates.remove(BusinessType.OFFICE);

                MarketConfiguration incompleteConfiguration = createConfiguration(rates);

                assertThrows(
                                IllegalArgumentException.class,
                                () -> incompleteConfiguration.rateFor(
                                                BusinessType.OFFICE));
        }

        @Test
        void shouldPreventModificationOfRates() {
                assertThrows(
                                UnsupportedOperationException.class,
                                () -> configuration.rates().put(
                                                BusinessType.OFFICE,
                                                new BigDecimal("9.99")));
        }

        @Test
        void shouldCreateDefensiveCopyOfRates() {
                rates.put(
                                BusinessType.OFFICE,
                                new BigDecimal("9.99"));

                assertEquals(
                                new BigDecimal("1.20"),
                                configuration.rateFor(BusinessType.OFFICE));
        }

        @Test
        void shouldPreserveConfigurationWhenOriginalRatesAreCleared() {
                rates.clear();

                assertEquals(4, configuration.rates().size());
        }
}