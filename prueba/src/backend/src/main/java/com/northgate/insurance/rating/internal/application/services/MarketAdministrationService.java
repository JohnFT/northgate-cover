package com.northgate.insurance.rating.internal.application.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketActivationRepositoryInterface;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface.StoredMarketConfiguration;
import com.northgate.insurance.rating.internal.domain.models.MarketActivation;
import com.northgate.insurance.rating.internal.domain.models.MarketActivation.Status;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Administration of market configurations: immutable versions and the periods
 * in which each one is in force. Past periods are never rewritten.
 */
public class MarketAdministrationService {

    /** A start or end a few minutes in the past (clock skew, slow form) is taken as "now". */
    static final Duration PAST_TOLERANCE = Duration.ofMinutes(5);
    private static final Pattern MARKET_ID = Pattern.compile("[A-Z][A-Z0-9_]{2,49}");

    private final MarketConfigurationRepositoryInterface configurations;
    private final MarketActivationRepositoryInterface activations;
    private final Clock clock;

    public MarketAdministrationService(MarketConfigurationRepositoryInterface configurations,
            MarketActivationRepositoryInterface activations, Clock clock) {
        this.configurations = Objects.requireNonNull(configurations);
        this.activations = Objects.requireNonNull(activations);
        this.clock = Objects.requireNonNull(clock);
    }

    public record NewVersion(String marketId, String currency, BigDecimal minimumInsuredValue,
            BigDecimal maximumInsuredValue, BigDecimal minimumPremium, BigDecimal riskLoadingThreshold,
            BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold, Map<BusinessType, BigDecimal> rates) {}

    public record Overview(List<StoredMarketConfiguration> configurations, List<MarketActivation> activations,
            Instant now) {}

    @Transactional(readOnly = true)
    public Overview overview() {
        return new Overview(configurations.findAll(), activations.findAll(), clock.instant());
    }

    /** Registers the next version of the market (version 1 for a new market). */
    @Transactional
    public MarketConfiguration createVersion(NewVersion request, UUID actor) {
        var currency = validate(request);
        int latest = configurations.latestVersion(request.marketId());
        if (latest > 0) {
            var previous = configurations.findById(new MarketConfigurationId(request.marketId(), latest))
                    .orElseThrow();
            if (!previous.currency().equals(currency)) {
                throw invalidConfiguration("A market keeps its currency: " + request.marketId() + " is in "
                        + previous.currency().getCurrencyCode());
            }
        }
        int version = latest + 1;
        var configuration = new MarketConfiguration(new MarketConfigurationId(request.marketId(), version), version,
                currency, request.minimumInsuredValue(), request.maximumInsuredValue(), request.minimumPremium(),
                request.riskLoadingThreshold(), request.riskLoadingFactor(), request.manualReviewThreshold(),
                request.rates());
        configurations.append(configuration, actor);
        return configuration;
    }

    /**
     * Puts a version in force from {@code validFrom} (null = now) until {@code validTo}
     * (null = open-ended). With {@code replace}, periods of the currency that started
     * earlier and overlap are ended at {@code validFrom}; any other overlap is a conflict.
     */
    @Transactional
    public MarketActivation schedule(MarketConfigurationId id, Instant validFrom, Instant validTo, boolean replace,
            UUID actor) {
        var configuration = configurations.findById(id).orElseThrow(() -> new BusinessException(
                ErrorCode.MARKET_VERSION_NOT_FOUND,
                "Market configuration not found: " + id.marketId() + " v" + id.version()));
        var now = micros(clock.instant());
        var from = notInThePast(validFrom == null ? now : micros(validFrom), now, "validFrom");
        validTo = validTo == null ? null : micros(validTo);
        if (validTo != null && !validTo.isAfter(from)) {
            throw invalidActivation("validTo must be after validFrom");
        }
        var currency = configuration.currency();
        activations.lockCurrency(currency);
        var overlapping = activations.findOverlapping(currency, from, validTo, new UUID(0, 0));
        var blocking = overlapping.stream().filter(a -> !replace || !a.validFrom().isBefore(from)).toList();
        if (!blocking.isEmpty()) {
            throw new BusinessException(ErrorCode.MARKET_ACTIVATION_OVERLAP,
                    "Another version of " + currency.getCurrencyCode() + " is in force in that period",
                    Map.of("activationIds", blocking.stream().map(a -> a.id().toString()).toList()));
        }
        for (var previous : overlapping) {
            activations.updateEnd(previous.endAt(from, actor, now));
        }
        var activation = new MarketActivation(UUID.randomUUID(), id, currency, from, validTo, actor, now, null, null);
        activations.insert(activation);
        return activation;
    }

    /** Ends a period at {@code endAt} (null = now); only periods not yet ended, and never in the past. */
    @Transactional
    public MarketActivation end(UUID activationId, Instant endAt, UUID actor) {
        var activation = find(activationId);
        activations.lockCurrency(activation.currency());
        var now = micros(clock.instant());
        if (activation.statusAt(now) == Status.ENDED) {
            throw notChangeable("The period has already ended");
        }
        var end = notInThePast(endAt == null ? now : micros(endAt), now, "endAt");
        if (!end.isAfter(activation.validFrom())) {
            throw invalidActivation("The period has not started yet: cancel it instead");
        }
        if (activation.validTo() != null && !end.isBefore(activation.validTo())) {
            throw invalidActivation("A period can only be shortened");
        }
        var ended = activation.endAt(end, actor, now);
        activations.updateEnd(ended);
        return ended;
    }

    /** Removes a period that has not started yet. */
    @Transactional
    public void cancel(UUID activationId) {
        var activation = find(activationId);
        activations.lockCurrency(activation.currency());
        if (activation.statusAt(clock.instant()) != Status.SCHEDULED) {
            throw notChangeable("Only a period that has not started can be cancelled");
        }
        activations.delete(activationId);
    }

    /** PostgreSQL keeps microseconds; Linux clocks give nanoseconds. Store and return the same instant. */
    private static Instant micros(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }

    private MarketActivation find(UUID id) {
        return activations.findById(id).orElseThrow(() -> new BusinessException(
                ErrorCode.MARKET_ACTIVATION_NOT_FOUND, "Market activation not found"));
    }

    private static Instant notInThePast(Instant value, Instant now, String field) {
        if (!value.isBefore(now)) {
            return value;
        }
        if (value.isBefore(now.minus(PAST_TOLERANCE))) {
            throw invalidActivation(field + " cannot be in the past");
        }
        return now;
    }

    private static Currency validate(NewVersion r) {
        if (r.marketId() == null || !MARKET_ID.matcher(r.marketId()).matches()) {
            throw invalidConfiguration("marketId must be 3-50 upper-case letters, digits or _");
        }
        Currency currency;
        try {
            currency = Currency.getInstance(r.currency());
        } catch (RuntimeException e) {
            throw invalidConfiguration("Unknown currency");
        }
        positive(r.minimumInsuredValue(), "minimumInsuredValue");
        positive(r.maximumInsuredValue(), "maximumInsuredValue");
        positive(r.minimumPremium(), "minimumPremium");
        positive(r.riskLoadingThreshold(), "riskLoadingThreshold");
        positive(r.manualReviewThreshold(), "manualReviewThreshold");
        if (r.maximumInsuredValue().compareTo(r.minimumInsuredValue()) <= 0) {
            throw invalidConfiguration("maximumInsuredValue must be greater than minimumInsuredValue");
        }
        if (r.riskLoadingFactor() == null || r.riskLoadingFactor().compareTo(BigDecimal.ONE) < 0
                || r.riskLoadingFactor().compareTo(BigDecimal.valueOf(5)) > 0) {
            throw invalidConfiguration("riskLoadingFactor must be between 1 and 5");
        }
        if (r.rates() == null || !r.rates().keySet().containsAll(Arrays.asList(BusinessType.values()))) {
            throw invalidConfiguration("A rate is required for every business type");
        }
        r.rates().forEach((type, rate) -> positive(rate, "rates." + type));
        return currency;
    }

    private static void positive(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0) {
            throw invalidConfiguration(field + " must be greater than 0");
        }
    }

    private static BusinessException invalidConfiguration(String message) {
        return new BusinessException(ErrorCode.INVALID_MARKET_CONFIGURATION, message);
    }

    private static BusinessException invalidActivation(String message) {
        return new BusinessException(ErrorCode.INVALID_MARKET_ACTIVATION, message);
    }

    private static BusinessException notChangeable(String message) {
        return new BusinessException(ErrorCode.MARKET_ACTIVATION_NOT_CHANGEABLE, message);
    }
}
