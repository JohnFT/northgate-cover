package com.northgate.insurance.projection.internal.application.ordering;

import java.util.List;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.VersionCompleteness;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Decides whether the staged events of one aggregate version form the whole
 * version.
 *
 * <p>
 * The envelope carries {@code aggregateVersion} and {@code eventSequence}
 * but not the number of events in the version, so completeness cannot be
 * read from the events alone (ADR 0003, "Version completeness"). Policies
 * therefore encode, per lifecycle event, which other events the producing
 * command always emits with it.
 */
public interface VersionCompletenessPolicyInterface {

    ProjectionConsumer consumer();

    /**
     * @param events staged events of {@code aggregateVersion}, ordered by
     *               sequence; never null
     */
    VersionCompleteness evaluate(long aggregateVersion, List<IntegrationEvent> events);
}
