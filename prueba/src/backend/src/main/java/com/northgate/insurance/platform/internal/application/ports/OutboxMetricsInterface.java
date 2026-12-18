package com.northgate.insurance.platform.internal.application.ports;

import java.time.Duration;

import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;

/**
 * Outbound port for outbox metrics. Labels are bounded enumerations only
 * (publication status, outcome); never event ids, aggregate ids or routing
 * keys.
 */
public interface OutboxMetricsInterface {

    void recordPublication(PublicationStatus status, Duration latency);

    void recordRetryScheduled();

    void recordFailed(String reason);

    void recordOwnershipLost(String transition);

    void recordExhaustedRecovered(int count);

    void recordReplay();

    void updateStatistics(OutboxStatistics statistics);
}
