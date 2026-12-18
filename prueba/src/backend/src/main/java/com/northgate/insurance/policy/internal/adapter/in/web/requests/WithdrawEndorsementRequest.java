package com.northgate.insurance.policy.internal.adapter.in.web.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WithdrawEndorsementRequest(

        @NotBlank @Size(max = 500) String reason

) {
}