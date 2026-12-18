package com.northgate.simple.quotation.base.task;

import org.springframework.stereotype.Component;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.quotation.base.dto.request.QuoteSimulationRequest;
import com.northgate.simple.quotation.base.dto.response.QuoteSimulationResponse;
import com.northgate.simple.quotation.base.interfaces.SimulateQuoteTaskInterface;
import com.northgate.simple.quotation.base.marshaller.QuoteMarshaller;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.PremiumCalculationService;

@Component
public class SimulateQuoteTask implements SimulateQuoteTaskInterface {

    private final MarketCatalog markets;
    private final SimpleProperties properties;

    public SimulateQuoteTask(MarketCatalog markets, SimpleProperties properties) {
        this.markets = markets;
        this.properties = properties;
    }

    @Override
    public QuoteSimulationResponse execute(QuoteSimulationRequest request) {
        var market = markets.forCurrency(request.currency());
        var options = request.insuredValues().stream()
                .map(value -> QuoteMarshaller.toOption(
                        PremiumCalculationService.price(market, request.businessType(), value)))
                .toList();
        return QuoteMarshaller.toSimulation(market, properties.quote().startWindowDays(),
                properties.quote().coverageMonths(), options);
    }
}
