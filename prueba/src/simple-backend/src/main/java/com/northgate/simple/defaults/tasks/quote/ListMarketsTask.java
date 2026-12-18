package com.northgate.simple.defaults.tasks.quote;

import com.northgate.simple.defaults.interfaces.ListMarketsTaskInterface;

import java.util.List;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.models.Market;
import com.northgate.simple.defaults.rules.MarketCatalog;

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
