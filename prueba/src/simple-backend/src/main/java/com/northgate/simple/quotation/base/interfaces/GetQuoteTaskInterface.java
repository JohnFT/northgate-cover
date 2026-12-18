package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.response.QuoteResponse;

import java.util.UUID;

/** Contract of GetQuoteTask. */
public interface GetQuoteTaskInterface {

    QuoteResponse execute(UUID quoteId);
}
