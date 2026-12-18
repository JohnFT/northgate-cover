package com.northgate.simple.defaults.beans.request;

import java.math.BigDecimal;

import com.northgate.simple.defaults.models.Enums.BusinessType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record QuoteSimulationRequest(@NotNull BusinessType businessType, @NotNull @Positive BigDecimal insuredValue,
        @Pattern(regexp = "[A-Z]{3}") String currency) {
}
