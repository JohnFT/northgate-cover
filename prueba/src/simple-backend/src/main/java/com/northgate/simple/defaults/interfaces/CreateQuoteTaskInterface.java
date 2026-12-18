package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.CreateQuoteRequest;
import com.northgate.simple.defaults.beans.response.QuoteResponse;
import java.util.UUID;

/** Rates and stores a quote. Values above the review threshold wait for a risk decision. */
public interface CreateQuoteTaskInterface {

    QuoteResponse execute(CreateQuoteRequest request, UUID actor);
}
