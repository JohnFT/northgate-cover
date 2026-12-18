package com.northgate.insurance.platform.internal.application.services.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.function.DoubleSupplier;

/**
 * Exponential backoff with bounded "equal jitter".
 *
 * <p>
 * For attempt {@code n} (1-based, the attempt that just failed):
 *
 * <pre>
 * ceiling = min(maxDelay, initialDelay * 2^(n-1))
 * delay   = ceiling / 2 + random[0, 1) * ceiling / 2
 * </pre>
 *
 * The delay is never below half the exponential ceiling (so retries still
 * back off) and never above {@code maxDelay}; the random half spreads the
 * retries of many messages that failed together (broker outage) instead of
 * retrying them in lockstep. Computed in milliseconds with saturating
 * arithmetic, so large attempt numbers cannot overflow. The minimum delay is
 * 1 ms, because a retry must lie strictly in the future.
 */
public final class RetryBackoffPolicy {

    private final long initialDelayMillis;

    private final long maxDelayMillis;

    private final DoubleSupplier random;

    /**
     * @param random source of values in [0, 1); injectable for deterministic
     *               tests
     */
    public RetryBackoffPolicy(
            Duration initialDelay,
            Duration maxDelay,
            DoubleSupplier random) {

        Objects.requireNonNull(initialDelay, "Initial delay is required");
        Objects.requireNonNull(maxDelay, "Maximum delay is required");

        this.random = Objects.requireNonNull(random, "Random source is required");

        if (initialDelay.isNegative() || initialDelay.isZero()) {
            throw new IllegalArgumentException("Initial delay must be positive");
        }

        if (maxDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException("Maximum delay must not be below the initial delay");
        }

        this.initialDelayMillis = Math.max(1, initialDelay.toMillis());
        this.maxDelayMillis = Math.max(this.initialDelayMillis, maxDelay.toMillis());
    }

    public Duration delayAfter(int failedAttempt) {

        if (failedAttempt < 1) {
            throw new IllegalArgumentException("Attempt must be positive");
        }

        long ceiling = ceilingMillis(failedAttempt);

        double sample = random.getAsDouble();

        if (Double.isNaN(sample) || sample < 0.0 || sample >= 1.0) {
            throw new IllegalStateException("Random source must return values in [0, 1)");
        }

        long half = ceiling / 2;

        long jitter = (long) (sample * (ceiling - half));

        return Duration.ofMillis(Math.max(1, Math.min(maxDelayMillis, half + jitter)));
    }

    /** Exponential ceiling without jitter, saturated at the maximum delay. */
    long ceilingMillis(int failedAttempt) {

        int exponent = failedAttempt - 1;

        // 2^62 already exceeds any representable delay in milliseconds.
        if (exponent >= 62) {
            return maxDelayMillis;
        }

        long multiplier = 1L << exponent;

        if (initialDelayMillis > maxDelayMillis / multiplier) {
            return maxDelayMillis;
        }

        return Math.min(maxDelayMillis, initialDelayMillis * multiplier);
    }
}
