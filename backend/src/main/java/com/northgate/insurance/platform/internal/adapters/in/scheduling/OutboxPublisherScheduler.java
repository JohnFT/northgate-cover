package com.northgate.insurance.platform.internal.adapters.in.scheduling;

import java.time.Duration;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import com.northgate.insurance.platform.internal.application.services.messaging.OutboxPublisherService;

/**
 * Runs publication cycles at a fixed delay. A fixed delay means a cycle never
 * overlaps the previous one on this instance; other instances are coordinated
 * by {@code FOR UPDATE SKIP LOCKED} and claim leases. No transaction
 * surrounds a cycle.
 *
 * <p>
 * Shutdown: {@link #stop()} runs before the scheduler is destroyed and makes
 * the current cycle stop claiming new messages after the message in flight.
 * A message whose publication is cut short is reclaimed after its lease
 * expires. Database or broker failures are logged and the next cycle retries.
 */
public class OutboxPublisherScheduler implements SchedulingConfigurer, SmartLifecycle {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxPublisherScheduler.class);

    private final OutboxPublisherService publisherService;

    private final Duration pollingInterval;

    private volatile boolean running;

    public OutboxPublisherScheduler(
            OutboxPublisherService publisherService,
            Duration pollingInterval) {

        this.publisherService = Objects.requireNonNull(publisherService);
        this.pollingInterval = Objects.requireNonNull(pollingInterval);
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(new FixedDelayTask(this::runSafely, pollingInterval, pollingInterval));
    }

    void runSafely() {

        if (!running) {
            return;
        }

        try {
            publisherService.publishPending(() -> running);
        } catch (RuntimeException exception) {
            LOGGER.error("Outbox publication cycle failed; retrying in {} ms",
                    pollingInterval.toMillis(), exception);
        }
    }

    @Override
    public void start() {
        running = true;
        LOGGER.info("Outbox publisher started (polling every {} ms)", pollingInterval.toMillis());
    }

    @Override
    public void stop() {
        running = false;
        LOGGER.info("Outbox publisher stopping: no new messages will be claimed");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Stop early during shutdown, before the web server and data source. */
    @Override
    public int getPhase() {
        return SmartLifecycle.DEFAULT_PHASE + 1000;
    }
}
