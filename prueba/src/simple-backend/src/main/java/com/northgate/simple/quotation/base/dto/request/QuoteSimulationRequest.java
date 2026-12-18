package com.northgate.simple.quotation.base.dto.request;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record QuoteSimulationRequest(@NotNull BusinessType businessType, @NotNull @Positive BigDecimal insuredValue,
        @Pattern(regexp = "[A-Z]{3}") String currency) {
}
