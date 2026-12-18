package com.northgate.simple.rating.base.task;

import com.northgate.simple.rating.base.interfaces.ListMarketsTaskInterface;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.service.MarketCatalog;

import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class ListMarketsTask implements ListMarketsTaskInterface {

    private final MarketCatalog markets;

    public ListMarketsTask(MarketCatalog markets) {
        this.markets = markets;
    }

    @Override
    public List<Market> execute() {
        return markets.all();
    }
}
