package com.northgate.insurance.platform.internal.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties(prefix = "northgate.platform.messaging")
public record MessagingProperties(

        @NotBlank String exchange,

        @NotBlank String deadLetterExchange,

        @Valid @NotNull QueueProperties quote,

        @Valid @NotNull QueueProperties policy,

        @Valid @NotNull PublisherProperties publisher,

        @Valid @NotNull MonitoringProperties monitoring) {

    public record MonitoringProperties(

            boolean enabled,

            @NotNull Duration interval) {
    }

    public record QueueProperties(

            @NotBlank String queue,

            @NotBlank String routingKey,

            @NotBlank String deadLetterQueue,

            @NotBlank String deadLetterRoutingKey) {
    }

    public record PublisherProperties(

            boolean enabled,

            @Min(1) int batchSize,

            @NotNull Duration pollingInterval,

            @NotNull Duration confirmTimeout,

            @NotNull Duration leaseDuration,

            @Min(1) int maxAttempts,

            @NotNull Duration initialRetryDelay,

            @NotNull Duration maxRetryDelay) {

        @AssertTrue(message = "Invalid publisher duration configuration")
        public boolean isDurationConfigurationValid() {

            if (!isPositive(pollingInterval)
                    || !isPositive(confirmTimeout)
                    || !isPositive(leaseDuration)
                    || !isPositive(initialRetryDelay)
                    || !isPositive(maxRetryDelay)) {
                return false;
            }

            return leaseDuration.compareTo(minimumLeaseDuration()) >= 0
                    && maxRetryDelay.compareTo(initialRetryDelay) >= 0;
        }

        /**
         * The lease must outlast one publication attempt with a margin:
         * connection establishment and the confirmation wait (bounded by
         * twice the confirm timeout, as the connection timeout is configured
         * at the same order of magnitude), serialization, scheduling delays
         * and the two short database transactions (10 s margin). With the
         * defaults: 2 x 5 s + 10 s = 20 s <= 30 s.
         */
        public Duration minimumLeaseDuration() {
            return confirmTimeout == null
                    ? Duration.ZERO
                    : confirmTimeout.multipliedBy(2).plus(LEASE_MARGIN);
        }

        private static final Duration LEASE_MARGIN = Duration.ofSeconds(10);

        private static boolean isPositive(Duration duration) {

            return duration != null
                    && !duration.isNegative()
                    && !duration.isZero();
        }
    }
}