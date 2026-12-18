package com.northgate.simple.quotation.base.interfaces;

import java.util.UUID;

import com.northgate.simple.quotation.base.dto.response.QuoteCommandResponse;

/** Approves or rejects a quote waiting for risk review. */
public interface ReviewQuoteTaskInterface {

    QuoteCommandResponse execute(UUID quoteId, boolean approve, String reason, UUID actor);
}
