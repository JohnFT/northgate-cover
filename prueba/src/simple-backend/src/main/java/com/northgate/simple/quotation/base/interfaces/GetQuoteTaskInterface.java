package com.northgate.simple.quotation.base.interfaces;

import java.util.UUID;

import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;

public interface GetQuoteTaskInterface {

    QuoteViewResponse execute(UUID quoteId);
}
