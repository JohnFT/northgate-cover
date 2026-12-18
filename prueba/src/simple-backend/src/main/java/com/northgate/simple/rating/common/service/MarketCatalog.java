package com.northgate.simple.rating.common.service;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.shared.exception.ApiException;

import java.util.List;

import org.springframework.stereotype.Component;

/** Markets from configuration: the latest version per currency rates new quotes. */
@Component
public class MarketCatalog {

    private final List<Market> markets;
    private final String defaultCurrency;

    public MarketCatalog(SimpleProperties properties) {
        this.markets = List.copyOf(properties.markets());
        this.defaultCurrency = properties.defaultCurrency();
    }

    public List<Market> all() {
        return markets;
    }

    public Market forCurrency(String currency) {
        String code = currency == null ? defaultCurrency : currency;
        return markets.stream()
                .filter(m -> m.currency().equals(code))
                .max((a, b) -> Integer.compare(a.version(), b.version()))
                .orElseThrow(() -> ApiException.invalid("MARKET_NOT_FOUND", "No market for currency " + code));
    }

    /** The exact version a quote or policy was rated with. */
    public Market byId(String id, int version) {
        return markets.stream()
                .filter(m -> m.id().equals(id) && m.version() == version)
                .findFirst()
                .orElseThrow(() -> ApiException.invalid("MARKET_NOT_FOUND", "Unknown market " + id + " v" + version));
    }
}
