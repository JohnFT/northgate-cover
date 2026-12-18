package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.request.QuoteSimulationRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteSimulationResponse;

/** Price preview of several insured values with the breakdown; nothing is stored. */
public interface SimulateQuoteTaskInterface {

    QuoteSimulationResponse execute(QuoteSimulationRequest request);
}
