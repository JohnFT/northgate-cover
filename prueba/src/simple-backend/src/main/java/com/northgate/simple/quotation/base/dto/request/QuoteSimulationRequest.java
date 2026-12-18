package com.northgate.simple.quotation.base.dto.request;

import java.math.BigDecimal;
import java.util.List;

import com.northgate.simple.shared.constants.Enums.BusinessType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Up to 20 insured values priced at once, in request order. */
public record QuoteSimulationRequest(@Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull BusinessType businessType,
        @NotNull @Size(min = 1, max = 20) List<@NotNull @Positive BigDecimal> insuredValues) {
}
