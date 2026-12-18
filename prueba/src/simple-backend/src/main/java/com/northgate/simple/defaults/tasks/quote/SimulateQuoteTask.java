package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.SimulateQuoteTaskInterface;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.beans.request.QuoteSimulationRequest;
import com.northgate.simple.defaults.beans.response.QuoteSimulationResponse;
import com.northgate.simple.defaults.rules.MarketCatalog;
import com.northgate.simple.defaults.rules.RatingRules;

/** Price preview with the breakdown; nothing is stored. */
@Component
public class SimulateQuoteTask implements SimulateQuoteTaskInterface {

    private final MarketCatalog markets;

    public SimulateQuoteTask(MarketCatalog markets) {
        this.markets = markets;
    }

    @Override
    public QuoteSimulationResponse execute(QuoteSimulationRequest request) {
        var market = markets.forCurrency(request.currency());
        return new QuoteSimulationResponse(market.id(), market.version(), market.currency(),
                RatingRules.price(market, request.businessType(), request.insuredValue()));
    }
}
