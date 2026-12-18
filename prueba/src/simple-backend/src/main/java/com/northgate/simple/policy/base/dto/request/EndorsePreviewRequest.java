package com.northgate.simple.policy.base.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record EndorsePreviewRequest(@NotNull @Positive BigDecimal insuredValue, @NotNull LocalDate effectiveDate) {
}
