
package com.northgate.insurance.rating.internal.adapter.configuration;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;

@DisplayName("Market Properties")
class MarketPropertiesTest {

    private MarketProperties.Market properties;

    @BeforeEach
    void setUp() {
        properties = new MarketProperties.Market(
                "EXERCISE_EUR",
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
    }

    @Test
    void shouldMapPropertiesToDomainConfiguration() {
        MarketConfiguration result = properties.toDomain();

        assertAll(
                () -> assertEquals(
                        properties.marketId(), result.id().marketId()),

                () -> assertEquals(
                        properties.version(), result.id().version()),

                () -> assertEquals(
                        properties.version(), result.version()),

                () -> assertEquals(
                        properties.currency(), result.currency()),

                () -> assertEquals(
                        properties.minimumInsuredValue(),
                        result.minimumInsuredValue()),

                () -> assertEquals(
                        properties.maximumInsuredValue(),
                        result.maximumInsuredValue()),

                () -> assertEquals(
                        properties.minimumPremium(),
                        result.minimumPremium()),

                () -> assertEquals(
                        properties.riskLoadingThreshold(),
                        result.riskLoadingThreshold()),

                () -> assertEquals(
                        properties.riskLoadingFactor(),
                        result.riskLoadingFactor()),

                () -> assertEquals(
                        properties.manualReviewThreshold(),
                        result.manualReviewThreshold()),

                () -> assertEquals(
                        properties.rates(), result.rates()));
    }

    @Test
    void shouldCreateImmutableDomainRates() {
        MarketConfiguration result = properties.toDomain();

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.rates().put(
                        BusinessType.OFFICE,
                        new BigDecimal("9.99")));
    }
}