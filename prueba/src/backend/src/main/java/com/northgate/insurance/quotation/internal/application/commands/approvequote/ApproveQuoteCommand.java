package com.northgate.insurance.quotation.internal.application.commands.approvequote;

import java.util.Objects;

import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.user.api.models.UserId;

public record ApproveQuoteCommand(QuoteId quoteId, UserId performedBy, String reason) {
    public ApproveQuoteCommand {
        Objects.requireNonNull(quoteId, "Quot ID is required.");

        Objects.requireNonNull(performedBy, "Performer ID is required.");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reson is required.");
        }

        reason = reason.strip();
    }

}
