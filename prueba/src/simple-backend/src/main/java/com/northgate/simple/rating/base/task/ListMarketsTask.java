package com.northgate.simple.rating.base.task;

import org.springframework.stereotype.Component;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.rating.base.dto.response.MarketsResponse;
import com.northgate.simple.rating.base.interfaces.ListMarketsTaskInterface;
import com.northgate.simple.rating.base.marshaller.MarketMarshaller;
import com.northgate.simple.rating.common.service.MarketCatalog;

@Component
public class ListMarketsTask implements ListMarketsTaskInterface {

    private final MarketCatalog markets;
    private final SimpleProperties properties;

    public ListMarketsTask(MarketCatalog markets, SimpleProperties properties) {
        this.markets = markets;
        this.properties = properties;
    }

    @Override
    public MarketsResponse execute() {
        return MarketMarshaller.toResponse(properties.defaultCurrency(), markets.active(),
                properties.quote().startWindowDays(), properties.quote().coverageMonths());
    }
}
