package com.northgate.insurance.quotation.internal.adapter.in.web.requests;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification;
import com.northgate.insurance.rating.api.models.BusinessType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateQuoteRequest(

        @NotBlank @Size(max = 255) String businessName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BusinessIdentification.Type businessIdType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 20) String businessIdNumber,
        String currency,

        @NotNull BusinessType businessType,

        @NotNull @Positive BigDecimal insuredValue,

        @NotNull LocalDate startDate,

        @Min(1) @Max(30) Integer validityDays,

        @NotBlank @Size(max = 500) String reason

) {
}