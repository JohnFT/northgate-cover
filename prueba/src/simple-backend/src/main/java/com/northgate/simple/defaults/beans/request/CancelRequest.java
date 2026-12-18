package com.northgate.simple.defaults.beans.request;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cancellation and its simulation (the simulation ignores the reason). */
public record CancelRequest(@NotNull LocalDate effectiveDate, @Size(max = 500) String reason) {
}
