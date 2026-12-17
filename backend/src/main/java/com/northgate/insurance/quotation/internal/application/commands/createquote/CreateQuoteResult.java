package com.northgate.insurance.quotation.internal.application.commands.createquote;

import java.util.UUID;

public record CreateQuoteResult(
        UUID quoteId,
        long aggregateVersion) {
}