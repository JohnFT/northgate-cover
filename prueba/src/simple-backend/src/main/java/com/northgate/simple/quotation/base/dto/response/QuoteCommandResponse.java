package com.northgate.simple.quotation.base.dto.response;

import java.util.UUID;

/** Create, approve and reject answer the quote and its new aggregate version. */
public record QuoteCommandResponse(UUID quoteId, long aggregateVersion) {
}
