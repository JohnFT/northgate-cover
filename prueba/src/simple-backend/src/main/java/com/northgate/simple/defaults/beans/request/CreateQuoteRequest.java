package com.northgate.simple.defaults.beans.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.northgate.simple.defaults.models.Enums.BusinessIdType;
import com.northgate.simple.defaults.models.Enums.BusinessType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateQuoteRequest(
        @NotBlank @Size(max = 255) String businessName,
        @NotNull BusinessIdType businessIdType,
        @NotBlank @Size(max = 20) String businessIdNumber,
        @NotNull BusinessType businessType,
        @NotNull @Positive BigDecimal insuredValue,
        @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull LocalDate startDate,
        @Min(1) @Max(30) Integer validityDays,
        @NotBlank @Size(max = 500) String reason) {
}
