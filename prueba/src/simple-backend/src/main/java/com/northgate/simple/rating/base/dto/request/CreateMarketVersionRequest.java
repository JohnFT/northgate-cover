package com.northgate.simple.rating.base.dto.request;

import java.math.BigDecimal;
import java.util.Map;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateMarketVersionRequest(@NotBlank String marketId, @NotBlank String currency,
        @NotNull @Positive BigDecimal minimumInsuredValue, @NotNull @Positive BigDecimal maximumInsuredValue,
        @NotNull @Positive BigDecimal minimumPremium, @NotNull @Positive BigDecimal riskLoadingThreshold,
        @NotNull @Positive BigDecimal riskLoadingFactor, @NotNull @Positive BigDecimal manualReviewThreshold,
        @NotNull Map<BusinessType, @NotNull @Positive BigDecimal> rates) {
}
