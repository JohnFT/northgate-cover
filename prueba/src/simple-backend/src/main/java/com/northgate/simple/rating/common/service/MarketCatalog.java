package com.northgate.simple.rating.common.service;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.rating.common.entity.MarketVersion;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.rating.common.repository.MarketPeriodRepository;
import com.northgate.simple.rating.common.repository.MarketVersionRepository;
import com.northgate.simple.shared.exception.ApiException;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Markets from the shared tables: the version in force now for each currency
 * rates new quotes; stored quotes and policies use their exact version.
 */
@Component
public class MarketCatalog {

    private final MarketVersionRepository versions;
    private final MarketPeriodRepository periods;
    private final JsonMapper json;
    private final String defaultCurrency;
    private final Clock clock;

    public MarketCatalog(MarketVersionRepository versions, MarketPeriodRepository periods, JsonMapper json,
            SimpleProperties properties, Clock clock) {
        this.versions = versions;
        this.periods = periods;
        this.json = json;
        this.defaultCurrency = properties.defaultCurrency();
        this.clock = clock;
    }

    /** The versions in force now, the default currency first. */
    public List<Market> active() {
        return periods.findAllInForce(clock.instant()).stream()
                .map(p -> byId(p.marketId(), p.version()))
                .sorted(Comparator.comparing((Market m) -> !m.currency().equals(defaultCurrency))
                        .thenComparing(Market::currency))
                .toList();
    }

    /** The version in force now for the currency (default currency when null). */
    public Market forCurrency(String currency) {
        String code = currency == null ? defaultCurrency : currency;
        return periods.findInForce(code, clock.instant())
                .map(p -> byId(p.marketId(), p.version()))
                .orElseThrow(() -> ApiException.invalid("UNSUPPORTED_CURRENCY",
                        "No market configuration in force for " + code));
    }

    /** The exact version a quote or policy was rated with. */
    public Market byId(String id, int version) {
        return versions.findById(new MarketVersion.Key(id, version)).map(this::toMarket)
                .orElseThrow(() -> ApiException.invalid("MARKET_NOT_FOUND", "Unknown market " + id + " v" + version));
    }

    public Market toMarket(MarketVersion stored) {
        JsonNode c = json.readTree(stored.configuration());
        Map<String, BigDecimal> rates = new LinkedHashMap<>();
        c.get("rates").properties().forEach(e -> rates.put(e.getKey(), e.getValue().decimalValue()));
        return new Market(stored.marketId(), stored.version(), c.get("currency").asString(),
                c.get("minimumInsuredValue").decimalValue(), c.get("maximumInsuredValue").decimalValue(),
                c.get("minimumPremium").decimalValue(), c.get("riskLoadingThreshold").decimalValue(),
                c.get("riskLoadingFactor").decimalValue(), c.get("manualReviewThreshold").decimalValue(), rates);
    }

    /** The JSON the main backend stores for a version (its MarketConfiguration record). */
    public String toJson(Market m) {
        var value = new LinkedHashMap<String, Object>();
        value.put("id", Map.of("marketId", m.id(), "version", m.version()));
        value.put("version", m.version());
        value.put("currency", m.currency());
        value.put("minimumInsuredValue", m.minimumInsuredValue());
        value.put("maximumInsuredValue", m.maximumInsuredValue());
        value.put("minimumPremium", m.minimumPremium());
        value.put("riskLoadingThreshold", m.riskLoadingThreshold());
        value.put("riskLoadingFactor", m.riskLoadingFactor());
        value.put("manualReviewThreshold", m.manualReviewThreshold());
        value.put("rates", m.rates());
        return json.writeValueAsString(value);
    }
}
