package com.northgate.insurance.platform.internal.application.services.messaging;

import java.util.Objects;

import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;

/** Refreshes the outbox statistics exposed as gauges. */
public class OutboxMonitoringService {

    private final OutboxPublicationRepositoryInterface repository;

    private final OutboxMetricsInterface metrics;

    public OutboxMonitoringService(
            OutboxPublicationRepositoryInterface repository,
            OutboxMetricsInterface metrics) {

        this.repository = Objects.requireNonNull(repository);
        this.metrics = Objects.requireNonNull(metrics);
    }

    public OutboxStatistics refresh() {
        OutboxStatistics statistics = repository.statistics();
        metrics.updateStatistics(statistics);
        return statistics;
    }
}
