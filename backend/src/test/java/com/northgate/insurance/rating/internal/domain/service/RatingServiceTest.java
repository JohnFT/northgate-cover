package com.northgate.insurance.rating.internal.domain.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.domain.services.RatingService;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

@DisplayName("Rating Service")
class RatingServiceTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    private RatingServiceInterface ratingService;

    private MarketConfiguration configuration;

    @ParameterizedTest
    @CsvSource({"OFFICE,10000,12,0,138,150", "RETAIL_SHOP,400000,840,0,0,840",
            "RESTAURANT,500000,1700,0,0,1700", "WORKSHOP,600000,2700,270,0,2970"})
    void breakdown(BusinessType type, BigDecimal amount, BigDecimal base, BigDecimal loading,
            BigDecimal adjustment, BigDecimal total) {
        var value = InsuredValue.of(amount, EUR);
        var result = ratingService.calculatePremiumBreakdown(type, value, configuration);
        assertEquals(0, base.compareTo(result.basePremium()));
        assertEquals(0, loading.compareTo(result.riskLoading()));
        assertEquals(0, adjustment.compareTo(result.minimumPremiumAdjustment()));
        assertEquals(loading.signum() > 0, result.riskLoadingApplied());
        assertEquals(new Money(total, EUR), result.annualPremium());
        assertEquals(result.annualPremium(), ratingService.calculatePremium(type, value));
    }

    @BeforeEach
    void setUp() {
        configuration = new MarketConfiguration(
                new MarketConfigurationId("EXERCISE_EUR", 1),
                1,
                EUR,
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

        ratingService = new RatingService(
                new FixedMarketConfigurationProvider(configuration));
    }

    private record FixedMarketConfigurationProvider(
            MarketConfiguration configuration)
            implements MarketConfigurationProviderInterface {

        @Override
        public java.util.List<MarketConfiguration> availableConfigurations() {
            return java.util.List.of(configuration);
        }

        @Override
        public MarketConfiguration getConfiguration(java.util.Currency currency) {
            return configuration;
        }

        @Override
        public MarketConfiguration getConfiguration() {
            return configuration;
        }

        @Override
        public MarketConfiguration getConfiguration(MarketConfigurationId id) {
            throw new UnsupportedOperationException();
        }
    }

    private InsuredValue insuredValue(String amount) {
        return InsuredValue.of(
                new BigDecimal(amount),
                EUR);
    }

    @Nested
    @DisplayName("Base premium calculation")
    class BasePremiumCalculation {

        @ParameterizedTest
        @CsvSource({
                "OFFICE, 200000, 240.00",
                "RETAIL_SHOP, 300000, 630.00",
                "RESTAURANT, 300000, 1020.00",
                "WORKSHOP, 300000, 1350.00"
        })
        void shouldCalculatePremiumByBusinessType(
                BusinessType businessType,
                String amount,
                String expected) {
            Money result = ratingService.calculatePremium(
                    businessType,
                    insuredValue(amount));

            assertEquals(
                    new BigDecimal(expected),
                    result.amount());

            assertEquals(EUR, result.currency());
        }
    }

    @Nested
    @DisplayName("Minimum premium")
    class MinimumPremium {

        @ParameterizedTest
        @CsvSource({
                "OFFICE, 10000",
                "RETAIL_SHOP, 10000",
                "RESTAURANT, 10000",
                "WORKSHOP, 10000"
        })
        void shouldApplyMinimumPremium(
                BusinessType businessType,
                String amount) {
            Money result = ratingService.calculatePremium(
                    businessType,
                    insuredValue(amount));

            assertEquals(
                    new BigDecimal("150.00"),
                    result.amount());
        }

        @Test
        void shouldPreservePremiumEqualToMinimum() {
            Money result = ratingService.calculatePremium(
                    BusinessType.OFFICE,
                    insuredValue("125000"));

            assertEquals(
                    new BigDecimal("150.00"),
                    result.amount());
        }
    }

    @Nested
    @DisplayName("Risk loading")
    class RiskLoading {

        @ParameterizedTest
        @CsvSource({
                "499999.99, 1700.00",
                "500000, 1700.00",
                "500000.01, 1870.00",
                "600000, 2244.00",
                "1000000, 3740.00"
        })
        void shouldApplyRiskLoadingOnlyAboveThreshold(
                String amount,
                String expected) {
            Money result = ratingService.calculatePremium(
                    BusinessType.RESTAURANT,
                    insuredValue(amount));

            assertEquals(
                    new BigDecimal(expected),
                    result.amount());
        }
    }

    @Nested
    @DisplayName("Insured value validation")
    class InsuredValueValidation {

        @Test
        void shouldAcceptMinimumInsuredValue() {
            assertDoesNotThrow(() -> ratingService.calculatePremium(
                    BusinessType.OFFICE,
                    insuredValue("10000")));
        }

        @Test
        void shouldAcceptMaximumInsuredValue() {
            Money result = ratingService.calculatePremium(
                    BusinessType.WORKSHOP,
                    insuredValue("2000000"));

            assertEquals(
                    new BigDecimal("9900.00"),
                    result.amount());
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "1",
                "9999",
                "9999.99",
                "2000000.01",
                "3000000"
        })
        void shouldRejectInsuredValueOutsideRange(
                String amount) {
            var exception = assertThrows(
                    BusinessException.class,
                    () -> ratingService.calculatePremium(
                            BusinessType.OFFICE,
                            insuredValue(amount)));

            assertEquals(
                    ErrorCode.INVALID_INSURED_VALUE,
                    exception.getCode());
        }

        @Test
        void shouldRejectNullInsuredValue() {
            assertThrows(
                    NullPointerException.class,
                    () -> ratingService.calculatePremium(
                            BusinessType.OFFICE,
                            null));
        }

        @Test
        void shouldRejectDifferentCurrency() {
            InsuredValue value = InsuredValue.of(
                    new BigDecimal("300000"),
                    Currency.getInstance("USD"));

            var exception = assertThrows(
                    BusinessException.class,
                    () -> ratingService.calculatePremium(
                            BusinessType.OFFICE,
                            value));

            assertEquals(
                    ErrorCode.INVALID_CURRENCY,
                    exception.getCode());
        }
    }

    @Nested
    @DisplayName("Precision and rounding")
    class PrecisionAndRounding {

        @ParameterizedTest
        @CsvSource({
                "125012.49, 150.01",
                "125012.50, 150.02",
                "125012.51, 150.02"
        })
        void shouldRoundUsingHalfUp(
                String amount,
                String expected) {
            Money result = ratingService.calculatePremium(
                    BusinessType.OFFICE,
                    insuredValue(amount));

            assertEquals(
                    new BigDecimal(expected),
                    result.amount());

            assertEquals(2, result.amount().scale());
        }

        @Test
        void shouldAvoidIntermediateRounding() {
            Money result = ratingService.calculatePremium(
                    BusinessType.OFFICE,
                    insuredValue("500004.17"));

            assertEquals(
                    new BigDecimal("660.01"),
                    result.amount());
        }
    }
}