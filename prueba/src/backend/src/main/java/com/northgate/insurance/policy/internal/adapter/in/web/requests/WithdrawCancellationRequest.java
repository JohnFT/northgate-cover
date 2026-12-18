package com.northgate.insurance.policy.internal.adapter.in.web.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WithdrawCancellationRequest(

        @NotBlank @Size(max = 500) String reason

) {
}