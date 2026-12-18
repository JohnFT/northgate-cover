package com.northgate.simple.defaults.rules;

import java.time.Instant;

import com.northgate.simple.defaults.models.Enums.QuoteStatus;
import com.northgate.simple.defaults.models.entity.Quote;

/** OPEN quotes past their validity are EXPIRED (the stored status stays OPEN). */
public final class QuoteStatusRules {

    private QuoteStatusRules() {
    }

    public static String status(Quote quote, Instant now) {
        boolean expired = QuoteStatus.OPEN.name().equals(quote.status()) && !now.isBefore(quote.expiresAt());
        return expired ? QuoteStatus.EXPIRED.name() : quote.status();
    }
}
