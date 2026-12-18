package com.northgate.insurance.platform.internal.adapters.in.scheduling;

import java.time.Duration;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import com.northgate.insurance.platform.internal.application.services.idempotency.IdempotencyCleanupService;

/**
 * Runs the idempotency retention cleanup with Spring's built-in scheduling,
 * at a fixed delay between runs. Failures are logged and never stop later
 * runs.
 */
public class IdempotencyCleanupScheduler implements SchedulingConfigurer {

    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotencyCleanupScheduler.class);

    private final IdempotencyCleanupService cleanupService;

    private final Duration interval;

    public IdempotencyCleanupScheduler(
            IdempotencyCleanupService cleanupService,
            Duration interval) {

        this.cleanupService = Objects.requireNonNull(cleanupService);
        this.interval = Objects.requireNonNull(interval);
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {

        registrar.addFixedDelayTask(
                new FixedDelayTask(this::runSafely, interval, interval));
    }

    void runSafely() {

        try {

            cleanupService.purgeExpired();

        } catch (RuntimeException exception) {

            LOGGER.error("Idempotency record cleanup failed", exception);
        }
    }
}
