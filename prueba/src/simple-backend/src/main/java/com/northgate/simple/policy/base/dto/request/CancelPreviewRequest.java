package com.northgate.simple.policy.base.dto.request;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record CancelPreviewRequest(@NotNull LocalDate effectiveDate) {
}
