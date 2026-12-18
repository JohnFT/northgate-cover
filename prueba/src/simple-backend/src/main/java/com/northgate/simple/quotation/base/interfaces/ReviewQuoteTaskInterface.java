package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.response.QuoteResponse;

import java.util.UUID;

/** Approves or rejects a quote waiting for risk review. */
public interface ReviewQuoteTaskInterface {

    QuoteResponse execute(UUID quoteId, boolean approve, String reason, UUID actor);
}
