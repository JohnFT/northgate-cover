package com.northgate.insurance.rating.internal.adapter.configuration;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;

import java.math.BigDecimal;
import java.util.Currency;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import org.springframework.beans.factory.annotation.Autowired;
import com.northgate.insurance.support.ApplicationIntegrationTest;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Rating Configuration Integration")
class RatingConfigurationTest extends ApplicationIntegrationTest {

    @Autowired
    private MarketConfigurationProviderInterface provider;

    @Autowired
    private RatingServiceInterface ratingService;

    @Test
    void shouldRegisterConfigurationProvider() {
        assertNotNull(provider);
    }

    @Test
    void shouldRegisterRatingService() {
        assertNotNull(ratingService);
    }

    @Test
    void shouldLoadTheInitialMarketConfigurationFromTheDatabase() {
        MarketConfiguration configuration =
            provider.getConfiguration();

        assertAll(
            () -> assertEquals(
                "EXERCISE_EUR",
                configuration.id().marketId()),

            () -> assertEquals(
                1,
                configuration.version()),

            () -> assertEquals(
                Currency.getInstance("EUR"),
                configuration.currency()),

            () -> assertEquals(
                0,
                new BigDecimal("3.40").compareTo(
                    configuration.rateFor(
                        BusinessType.RESTAURANT
                    )
                )
            )
        );
    }

    @Test
    void shouldCalculatePremiumUsingConfiguredRates() {
        InsuredValue value = InsuredValue.of(
            new BigDecimal("600000"),
            Currency.getInstance("EUR")
        );

        Money result = ratingService.calculatePremium(
            BusinessType.RESTAURANT,
            value
        );

        assertEquals(
            new BigDecimal("2244.00"),
            result.amount()
        );
    }
}