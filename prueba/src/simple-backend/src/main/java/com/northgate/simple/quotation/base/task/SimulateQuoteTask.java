package com.northgate.simple.quotation.base.task;

import com.northgate.simple.quotation.base.dto.request.QuoteSimulationRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteSimulationResponse;
import com.northgate.simple.quotation.base.interfaces.SimulateQuoteTaskInterface;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.PremiumCalculationService;

import org.springframework.stereotype.Component;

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
                PremiumCalculationService.price(market, request.businessType(), request.insuredValue()));
    }
}
