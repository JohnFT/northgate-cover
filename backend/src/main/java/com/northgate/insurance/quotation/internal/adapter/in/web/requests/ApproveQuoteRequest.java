package com.northgate.insurance.quotation.internal.adapter.in.web.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApproveQuoteRequest(

        @NotBlank @Size(max = 500) String reason

) {
}