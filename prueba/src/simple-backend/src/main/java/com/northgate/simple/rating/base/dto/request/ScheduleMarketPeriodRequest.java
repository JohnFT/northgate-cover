package com.northgate.simple.rating.base.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** validFrom null = now; validTo null = open-ended; replace ends earlier overlapping periods at validFrom. */
public record ScheduleMarketPeriodRequest(@NotBlank String marketId, @NotNull @Positive Integer version,
        Instant validFrom, Instant validTo, Boolean replace) {
}
