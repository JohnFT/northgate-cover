package com.northgate.simple.quotation.common.service;

import com.northgate.simple.shared.constants.Enums.QuoteStatus;

import com.northgate.simple.quotation.common.entity.Quote;

import java.time.Instant;

/** OPEN quotes past their validity are EXPIRED (the stored status stays OPEN). */
public final class QuoteStatusService {

    private QuoteStatusService() {
    }

    public static String status(Quote quote, Instant now) {
        boolean expired = QuoteStatus.OPEN.name().equals(quote.status()) && !now.isBefore(quote.expiresAt());
        return expired ? QuoteStatus.EXPIRED.name() : quote.status();
    }
}
