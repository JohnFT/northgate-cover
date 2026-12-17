package com.northgate.insurance.quotation.internal.adapter.in.web.responses;

import java.util.UUID;

public record RejectQuoteResponse(

        UUID quoteId,

        long aggregateVersion

) {
}