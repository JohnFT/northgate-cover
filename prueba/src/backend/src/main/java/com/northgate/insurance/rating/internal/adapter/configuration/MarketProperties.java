package com.northgate.insurance.rating.internal.adapter.configuration;

import java.util.Currency;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The currency offered first. The markets themselves (versions and periods in
 * force) live in write_model.market_configurations / market_activations.
 */
@ConfigurationProperties(prefix = "northgate.market")
public record MarketProperties(Currency defaultCurrency) {
}
