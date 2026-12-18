package com.northgate.simple.task.quote;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.request.QuoteSimulationRequest;
import com.northgate.simple.bean.response.QuoteSimulationResponse;
import com.northgate.simple.rules.MarketCatalog;
import com.northgate.simple.rules.RatingRules;

/** Price preview with the breakdown; nothing is stored. */
@Component
public class SimulateQuoteTask {

    private final MarketCatalog markets;

    public SimulateQuoteTask(MarketCatalog markets) {
        this.markets = markets;
    }

    public QuoteSimulationResponse execute(QuoteSimulationRequest request) {
        var market = markets.forCurrency(request.currency());
        return new QuoteSimulationResponse(market.id(), market.version(), market.currency(),
                RatingRules.price(market, request.businessType(), request.insuredValue()));
    }
}
