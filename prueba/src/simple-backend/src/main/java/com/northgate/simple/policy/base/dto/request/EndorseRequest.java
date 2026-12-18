package com.northgate.simple.policy.base.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Endorsement and its simulation (the simulation ignores the reason). */
public record EndorseRequest(@NotNull @Positive BigDecimal insuredValue, @NotNull LocalDate effectiveDate,
        @Size(max = 500) String reason) {
}
