package com.northgate.simple.config;

import com.northgate.simple.rating.common.model.Market;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("simple")
public record SimpleProperties(
        Jwt jwt,
        Duration temporaryPasswordTtl,
        String policyNumberSequence,
        String defaultCurrency,
        QuoteRules quote,
        List<Market> markets,
        Sync sync) {

    public record Jwt(String secret, Duration ttl) {
    }

    public record QuoteRules(int startWindowDays, int maxValidityDays) {
    }

    public record Sync(boolean enabled, String exchange, String queue, String targetQueue, String deadLetterExchange,
            String publishPrefix, Duration relayInterval) {
    }
}
