package com.northgate.insurance.platform.internal.adapters.out.metrics;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Micrometer outbox metrics. Every tag value comes from a closed set
 * (publication status, failure reason, transition), so cardinality is
 * bounded. Gauges read the last statistics snapshot refreshed by the
 * monitoring task, never the database on scrape.
 *
 * <ul>
 * <li>{@code northgate.outbox.messages{status}}: gauge per publication status</li>
 * <li>{@code northgate.outbox.oldest.unpublished.age}: seconds since the oldest
 * PENDING/PROCESSING message occurred</li>
 * <li>{@code northgate.outbox.publication{status}}: timer of publication attempts</li>
 * <li>{@code northgate.outbox.retries}, {@code northgate.outbox.failures{reason}},
 * {@code northgate.outbox.ownership.lost{transition}},
 * {@code northgate.outbox.exhausted.recovered}, {@code northgate.outbox.replays}</li>
 * </ul>
 */
public class MicrometerOutboxMetrics implements OutboxMetricsInterface {

    private static final String PREFIX = "northgate.outbox.";

    private final MeterRegistry registry;

    private final Clock clock;

    private final AtomicReference<OutboxStatistics> snapshot = new AtomicReference<>(OutboxStatistics.empty());

    private final Counter retries;

    private final Counter exhaustedRecovered;

    private final Counter replays;

    public MicrometerOutboxMetrics(MeterRegistry registry, Clock clock) {

        this.registry = Objects.requireNonNull(registry);
        this.clock = Objects.requireNonNull(clock);

        gauge("pending", stats -> stats.pending());
        gauge("processing", stats -> stats.processing());
        gauge("published", stats -> stats.published());
        gauge("failed", stats -> stats.failed());

        Gauge.builder(PREFIX + "oldest.unpublished.age", snapshot, this::oldestUnpublishedAgeSeconds)
                .description("Age of the oldest unpublished outbox message")
                .baseUnit("seconds")
                .register(registry);

        this.retries = Counter.builder(PREFIX + "retries")
                .description("Publication retries scheduled")
                .register(registry);

        this.exhaustedRecovered = Counter.builder(PREFIX + "exhausted.recovered")
                .description("Messages marked FAILED by the exhausted-attempt recovery")
                .register(registry);

        this.replays = Counter.builder(PREFIX + "replays")
                .description("Manual replays of FAILED messages")
                .register(registry);
    }

    @Override
    public void recordPublication(PublicationStatus status, Duration latency) {
        Timer.builder(PREFIX + "publication")
                .description("Outbox publication attempts by outcome")
                .tag("status", status.name().toLowerCase(Locale.ROOT))
                .register(registry)
                .record(latency);
    }

    @Override
    public void recordRetryScheduled() {
        retries.increment();
    }

    @Override
    public void recordFailed(String reason) {
        Counter.builder(PREFIX + "failures")
                .description("Messages marked FAILED by the publisher")
                .tag("reason", reason)
                .register(registry)
                .increment();
    }

    @Override
    public void recordOwnershipLost(String transition) {
        Counter.builder(PREFIX + "ownership.lost")
                .description("Publication results discarded because the claim was lost")
                .tag("transition", transition)
                .register(registry)
                .increment();
    }

    @Override
    public void recordExhaustedRecovered(int count) {
        exhaustedRecovered.increment(count);
    }

    @Override
    public void recordReplay() {
        replays.increment();
    }

    @Override
    public void updateStatistics(OutboxStatistics statistics) {
        snapshot.set(Objects.requireNonNull(statistics));
    }

    private void gauge(String status, java.util.function.ToDoubleFunction<OutboxStatistics> value) {
        Gauge.builder(PREFIX + "messages", snapshot, reference -> value.applyAsDouble(reference.get()))
                .description("Outbox messages by publication status")
                .tag("status", status)
                .register(registry);
    }

    private double oldestUnpublishedAgeSeconds(AtomicReference<OutboxStatistics> reference) {
        Instant oldest = reference.get().oldestUnpublishedOccurredAt();

        if (oldest == null) {
            return 0;
        }

        return Math.max(0, Duration.between(oldest, clock.instant()).toMillis() / 1000.0);
    }
}
