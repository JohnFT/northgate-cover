package com.northgate.insurance.quotation.internal.application.commands.rejectquote;

import java.util.UUID;

public record RejectQuoteResult(
        UUID quoteId,
        long aggregateVersion) {
}