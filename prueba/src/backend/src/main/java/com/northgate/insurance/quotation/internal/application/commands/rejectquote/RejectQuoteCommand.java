package com.northgate.insurance.quotation.internal.application.commands.rejectquote;

import java.util.Objects;

import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.user.api.models.UserId;

public record RejectQuoteCommand(
        QuoteId quoteId,
        UserId performedBy,
        String reason) {

    public RejectQuoteCommand {

        Objects.requireNonNull(quoteId, "Quote ID is required");

        Objects.requireNonNull(
                performedBy,
                "Performed by is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Reason is required");
        }

        reason = reason.strip();
    }
}