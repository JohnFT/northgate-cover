package com.northgate.simple.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.simple.rating.common.model.Market;

@ConfigurationProperties("simple")
public record SimpleProperties(
        Jwt jwt,
        Cookie cookie,
        Passwords passwords,
        String serviceKey,
        String policyNumberSequence,
        String defaultCurrency,
        QuoteRules quote,
        List<Market> markets,
        Sync sync) {

    /** Access token, refresh token (rotated) and absolute session lifetime. */
    public record Jwt(String secret, Duration accessTtl, Duration refreshTtl, Duration sessionTtl) {
    }

    /** Refresh token cookie, like the main backend's. */
    public record Cookie(String name, boolean secure, String sameSite, String path) {
    }

    /** Initial password (the id number), emailed temporary passwords and the password length policy. */
    public record Passwords(Duration initialTtl, Duration temporaryTtl, Duration reissueInterval, int minimumLength,
            int maximumLength) {
    }

    public record QuoteRules(int startWindowDays, int maxValidityDays, int coverageMonths) {
    }

    public record Sync(boolean enabled, String exchange, String queue, String targetQueue, String deadLetterExchange,
            String publishPrefix, Duration relayInterval, boolean backfillOnStartup) {
    }
}
