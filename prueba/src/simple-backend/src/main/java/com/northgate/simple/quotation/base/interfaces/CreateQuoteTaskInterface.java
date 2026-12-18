package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.request.CreateQuoteRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteResponse;

import java.util.UUID;

/** Rates and stores a quote. Values above the review threshold wait for a risk decision. */
public interface CreateQuoteTaskInterface {

    QuoteResponse execute(CreateQuoteRequest request, UUID actor);
}
