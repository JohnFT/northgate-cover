package com.northgate.simple.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.simple.bean.model.Market;

@ConfigurationProperties("simple")
public record SimpleProperties(
        Jwt jwt,
        Admin admin,
        String policyNumberSequence,
        String defaultCurrency,
        QuoteRules quote,
        List<Market> markets,
        Sync sync) {

    public record Jwt(String secret, Duration ttl) {
    }

    public record Admin(String username, String password) {
    }

    public record QuoteRules(int startWindowDays, int maxValidityDays) {
    }

    public record Sync(boolean enabled, String exchange, String queue, String targetQueue, String deadLetterExchange,
            String publishPrefix, Duration relayInterval) {
    }
}
