package com.northgate.simple.rating.common.service;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.shared.exception.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PremiumCalculationServiceTest {

    static final Market EUR = new Market("EXERCISE_EUR", 1, "EUR", new BigDecimal("10000"),
            new BigDecimal("2000000"), new BigDecimal("150"), new BigDecimal("500000"), new BigDecimal("1.10"),
            new BigDecimal("500000"), Map.of("OFFICE", new BigDecimal("1.20"), "RETAIL_SHOP",
                    new BigDecimal("2.10"), "RESTAURANT", new BigDecimal("3.40"), "WORKSHOP", new BigDecimal("4.50")));

    @Test
    void basePremiumIsInsuredValuePerMilleTimesRate() {
        var p = PremiumCalculationService.price(EUR, BusinessType.RESTAURANT, new BigDecimal("200000"));
        assertThat(p.basePremium()).isEqualByComparingTo("680.00");
        assertThat(p.riskLoadingApplied()).isFalse();
        assertThat(p.annualPremium()).isEqualByComparingTo("680.00");
        assertThat(p.manualReviewRequired()).isFalse();
    }

    @Test
    void minimumPremiumApplies() {
        var p = PremiumCalculationService.price(EUR, BusinessType.OFFICE, new BigDecimal("50000"));
        assertThat(p.basePremium()).isEqualByComparingTo("60.00");
        assertThat(p.minimumPremiumAdjustment()).isEqualByComparingTo("90.00");
        assertThat(p.annualPremium()).isEqualByComparingTo("150.00");
    }

    @Test
    void riskLoadingOnlyStrictlyAboveThreshold() {
        var atThreshold = PremiumCalculationService.price(EUR, BusinessType.WORKSHOP, new BigDecimal("500000"));
        assertThat(atThreshold.riskLoadingApplied()).isFalse();
        assertThat(atThreshold.annualPremium()).isEqualByComparingTo("2250.00");

        var above = PremiumCalculationService.price(EUR, BusinessType.WORKSHOP, new BigDecimal("600000"));
        assertThat(above.riskLoadingApplied()).isTrue();
        assertThat(above.riskLoading()).isEqualByComparingTo("270.00");
        assertThat(above.annualPremium()).isEqualByComparingTo("2970.00");
        assertThat(above.manualReviewRequired()).isTrue();
    }

    @Test
    void rejectsValuesOutsideMarketLimits() {
        assertThatThrownBy(() -> PremiumCalculationService.price(EUR, BusinessType.OFFICE, new BigDecimal("9999")))
                .isInstanceOf(ApiException.class).hasMessageContaining("outside");
        assertThatThrownBy(() -> PremiumCalculationService.price(EUR, BusinessType.OFFICE, new BigDecimal("2000001")))
                .isInstanceOf(ApiException.class);
    }
}
