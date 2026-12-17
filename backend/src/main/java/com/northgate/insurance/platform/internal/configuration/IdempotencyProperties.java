package com.northgate.insurance.platform.internal.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * HTTP idempotency settings ({@code northgate.platform.idempotency}).
 *
 * @param retention   how long a completed record protects its key; default
 *                    24 hours, between 1 minute and 30 days
 * @param lockTimeout maximum wait for the scope lock held by a concurrent
 *                    request with the same key; default 5 seconds, between
 *                    100 ms and 60 seconds
 * @param retry       bounded retry of stale-snapshot claim conflicts
 * @param cleanup     expired record removal
 */
@ConfigurationProperties(prefix = "northgate.platform.idempotency")
public record IdempotencyProperties(
        Duration retention,
        Duration lockTimeout,
        Retry retry,
        Cleanup cleanup) {

    private static final Duration DEFAULT_RETENTION = Duration.ofHours(24);

    private static final Duration DEFAULT_LOCK_TIMEOUT = Duration.ofSeconds(5);

    public IdempotencyProperties {

        retention = retention == null ? DEFAULT_RETENTION : retention;
        lockTimeout = lockTimeout == null ? DEFAULT_LOCK_TIMEOUT : lockTimeout;
        retry = retry == null ? new Retry(null, null) : retry;
        cleanup = cleanup == null ? new Cleanup(null, null, null) : cleanup;

        requireBetween(retention, Duration.ofMinutes(1), Duration.ofDays(30),
                "Idempotency retention must be between 1 minute and 30 days");

        requireBetween(lockTimeout, Duration.ofMillis(100), Duration.ofSeconds(60),
                "Idempotency lock timeout must be between 100 ms and 60 s");
    }

    /**
     * @param maxAttempts total attempts, including the first; default 3,
     *                    between 1 and 10
     * @param backoff     pause before retry n is {@code n × backoff}; default
     *                    25 ms, between 0 and 1 second
     */
    public record Retry(Integer maxAttempts, Duration backoff) {

        public Retry {

            maxAttempts = maxAttempts == null ? 3 : maxAttempts;
            backoff = backoff == null ? Duration.ofMillis(25) : backoff;

            if (maxAttempts < 1 || maxAttempts > 10) {
                throw new IllegalArgumentException(
                        "Idempotency retry attempts must be between 1 and 10");
            }

            requireBetween(backoff, Duration.ZERO, Duration.ofSeconds(1),
                    "Idempotency retry backoff must be between 0 and 1 s");
        }
    }

    /**
     * @param enabled   whether this instance runs the cleanup; default true
     * @param interval  delay between runs (also the initial delay); default
     *                  15 minutes, between 10 seconds and 24 hours
     * @param batchSize maximum records deleted per transaction; default 500,
     *                  between 1 and 10,000
     */
    public record Cleanup(Boolean enabled, Duration interval, Integer batchSize) {

        public Cleanup {

            enabled = enabled == null ? Boolean.TRUE : enabled;
            interval = interval == null ? Duration.ofMinutes(15) : interval;
            batchSize = batchSize == null ? 500 : batchSize;

            requireBetween(interval, Duration.ofSeconds(10), Duration.ofHours(24),
                    "Idempotency cleanup interval must be between 10 s and 24 h");

            if (batchSize < 1 || batchSize > 10_000) {
                throw new IllegalArgumentException(
                        "Idempotency cleanup batch size must be between 1 and 10000");
            }
        }
    }

    private static void requireBetween(
            Duration value,
            Duration minimum,
            Duration maximum,
            String message) {

        if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
            throw new IllegalArgumentException(message);
        }
    }
}
