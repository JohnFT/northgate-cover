package com.northgate.simple.quotation.base.interfaces;

import java.util.UUID;

import com.northgate.simple.quotation.base.dto.request.CreateQuoteRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteCommandResponse;

/** Rates and stores a quote. Values above the review threshold wait for a risk decision. */
public interface CreateQuoteTaskInterface {

    QuoteCommandResponse execute(CreateQuoteRequest request, UUID actor);
}
