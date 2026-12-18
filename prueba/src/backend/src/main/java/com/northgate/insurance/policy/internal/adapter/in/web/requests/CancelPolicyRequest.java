package com.northgate.insurance.policy.internal.adapter.in.web.requests;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CancelPolicyRequest(

        @NotNull LocalDate effectiveDate,

        @NotBlank @Size(max = 500) String reason

) {
}