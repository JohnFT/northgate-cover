package com.northgate.insurance.platform.internal.adapters.in.scheduling;

import java.time.Duration;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import com.northgate.insurance.platform.internal.application.services.messaging.OutboxMonitoringService;

/** Refreshes outbox gauges periodically, independently of the publisher. */
public class OutboxMonitoringScheduler implements SchedulingConfigurer {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxMonitoringScheduler.class);

    private final OutboxMonitoringService monitoringService;

    private final Duration interval;

    public OutboxMonitoringScheduler(OutboxMonitoringService monitoringService, Duration interval) {
        this.monitoringService = Objects.requireNonNull(monitoringService);
        this.interval = Objects.requireNonNull(interval);
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(new FixedDelayTask(this::runSafely, interval, Duration.ofSeconds(5)));
    }

    void runSafely() {
        try {
            monitoringService.refresh();
        } catch (RuntimeException exception) {
            LOGGER.warn("Outbox statistics refresh failed: {}", exception.getClass().getSimpleName());
        }
    }
}
