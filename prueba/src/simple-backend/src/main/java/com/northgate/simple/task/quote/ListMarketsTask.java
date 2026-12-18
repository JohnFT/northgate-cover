package com.northgate.simple.task.quote;

import java.util.List;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.model.Market;
import com.northgate.simple.rules.MarketCatalog;

@Component
public class ListMarketsTask {

    private final MarketCatalog markets;

    public ListMarketsTask(MarketCatalog markets) {
        this.markets = markets;
    }

    public List<Market> execute() {
        return markets.all();
    }
}
