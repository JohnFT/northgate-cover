package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.QuoteResponse;
import java.util.UUID;

/** Approves or rejects a quote waiting for risk review. */
public interface ReviewQuoteTaskInterface {

    QuoteResponse execute(UUID quoteId, boolean approve, String reason, UUID actor);
}
