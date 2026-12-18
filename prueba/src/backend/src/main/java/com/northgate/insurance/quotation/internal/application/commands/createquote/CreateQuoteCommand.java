package com.northgate.insurance.quotation.internal.application.commands.createquote;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Objects;

import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.user.api.models.UserId;

public record CreateQuoteCommand(
        String businessName,
        BusinessIdentification.Type businessIdType,
        String businessIdNumber,
        String currency,
        BusinessType businessType,
        BigDecimal insuredValue,
        LocalDate startDate,
        Duration validityDuration,
        UserId performedBy,
        String reason) {

    public CreateQuoteCommand {
        if (businessName == null || businessName.isBlank()) {
            throw new IllegalArgumentException("Business Name is required.");
        }

        Objects.requireNonNull(businessType, "Business type is required.");
        Objects.requireNonNull(insuredValue, "Insured value is required.");
        Objects.requireNonNull(startDate, "Start date is required.");
        Objects.requireNonNull(performedBy, "Performed by is required.");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason is required.");
        }

        businessName = businessName.strip();
        reason = reason.strip();
    }
}
