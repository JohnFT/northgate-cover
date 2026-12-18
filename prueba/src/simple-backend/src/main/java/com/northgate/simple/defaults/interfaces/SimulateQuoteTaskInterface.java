package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.QuoteSimulationRequest;
import com.northgate.simple.defaults.beans.response.QuoteSimulationResponse;

/** Price preview with the breakdown; nothing is stored. */
public interface SimulateQuoteTaskInterface {

    QuoteSimulationResponse execute(QuoteSimulationRequest request);
}
