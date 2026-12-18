package com.northgate.simple.defaults.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.simple.defaults.models.Market;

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
