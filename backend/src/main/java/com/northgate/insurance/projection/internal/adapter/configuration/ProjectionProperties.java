package com.northgate.insurance.projection.internal.adapter.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Projection runtime settings ({@code northgate.projection}).
 *
 * @param checkpointLockTimeout bound of the wait for a checkpoint row lock
 * @param stalledThreshold      age after which staged events are reported as
 *                              a stalled aggregate
 */
@Validated
@ConfigurationProperties(prefix = "northgate.projection")
public record ProjectionProperties(

        @DefaultValue("5s") @NotNull Duration checkpointLockTimeout,

        @DefaultValue("5m") @NotNull Duration stalledThreshold,

        @DefaultValue @Valid @NotNull ConsumerProperties consumers,

        @DefaultValue @Valid @NotNull QueryProperties query) {

    /**
     * @param enabled        creates the RabbitMQ listener containers
     *                       ({@code PROJECTION_CONSUMERS_ENABLED})
     * @param maxAttempts    in-place attempts for transient failures before
     *                       dead-lettering
     */
    public record ConsumerProperties(

            @DefaultValue("false") boolean enabled,

            @DefaultValue("northgate.quote.projection") @NotBlank String quoteQueue,

            @DefaultValue("northgate.policy.projection") @NotBlank String policyQueue,

            @DefaultValue("1") @Min(1) @Max(16) int concurrency,

            @DefaultValue("4") @Min(1) @Max(32) int maxConcurrency,

            @DefaultValue("10") @Min(1) @Max(250) int prefetch,

            @DefaultValue("5") @Min(1) @Max(20) int maxAttempts,

            @DefaultValue("500ms") @NotNull Duration initialBackoff,

            @DefaultValue("8s") @NotNull Duration maxBackoff) {
    }

    /** @param maxPageSize upper bound of a query page */
    public record QueryProperties(

            @DefaultValue("20") @Min(1) @Max(200) int defaultPageSize,

            @DefaultValue("100") @Min(1) @Max(500) int maxPageSize) {
    }
}
