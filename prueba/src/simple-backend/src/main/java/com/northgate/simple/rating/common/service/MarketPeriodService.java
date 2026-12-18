package com.northgate.simple.rating.common.service;

import com.northgate.simple.rating.common.entity.MarketPeriod;
import com.northgate.simple.rating.common.model.Market;
import com.northgate.simple.shared.constants.Enums.BusinessType;
import com.northgate.simple.shared.exception.ApiException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Currency;
import java.util.regex.Pattern;

/** Rules of market versions and periods, the same as the main backend's. */
public final class MarketPeriodService {

    /** A start or end a few minutes in the past (clock skew, slow form) is taken as "now". */
    public static final Duration PAST_TOLERANCE = Duration.ofMinutes(5);
    private static final Pattern MARKET_ID = Pattern.compile("[A-Z][A-Z0-9_]{2,49}");

    public enum Status { SCHEDULED, ACTIVE, ENDED }

    private MarketPeriodService() {
    }

    public static Status status(MarketPeriod period, Instant now) {
        if (now.isBefore(period.validFrom())) {
            return Status.SCHEDULED;
        }
        return period.validTo() == null || now.isBefore(period.validTo()) ? Status.ACTIVE : Status.ENDED;
    }

    public static Instant notInThePast(Instant value, Instant now, String field) {
        if (!value.isBefore(now)) {
            return value;
        }
        if (value.isBefore(now.minus(PAST_TOLERANCE))) {
            throw ApiException.invalid("INVALID_MARKET_ACTIVATION", field + " cannot be in the past");
        }
        return now;
    }

    public static void validate(Market m) {
        if (m.id() == null || !MARKET_ID.matcher(m.id()).matches()) {
            throw invalid("marketId must be 3-50 upper-case letters, digits or _");
        }
        try {
            Currency.getInstance(m.currency());
        } catch (RuntimeException e) {
            throw invalid("Unknown currency");
        }
        positive(m.minimumInsuredValue(), "minimumInsuredValue");
        positive(m.maximumInsuredValue(), "maximumInsuredValue");
        positive(m.minimumPremium(), "minimumPremium");
        positive(m.riskLoadingThreshold(), "riskLoadingThreshold");
        positive(m.manualReviewThreshold(), "manualReviewThreshold");
        if (m.maximumInsuredValue().compareTo(m.minimumInsuredValue()) <= 0) {
            throw invalid("maximumInsuredValue must be greater than minimumInsuredValue");
        }
        if (m.riskLoadingFactor() == null || m.riskLoadingFactor().compareTo(BigDecimal.ONE) < 0
                || m.riskLoadingFactor().compareTo(BigDecimal.valueOf(5)) > 0) {
            throw invalid("riskLoadingFactor must be between 1 and 5");
        }
        if (m.rates() == null
                || !m.rates().keySet().containsAll(Arrays.stream(BusinessType.values()).map(Enum::name).toList())) {
            throw invalid("A rate is required for every business type");
        }
        m.rates().forEach((type, rate) -> positive(rate, "rates." + type));
    }

    private static void positive(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0) {
            throw invalid(field + " must be greater than 0");
        }
    }

    private static ApiException invalid(String message) {
        return ApiException.invalid("INVALID_MARKET_CONFIGURATION", message);
    }
}
