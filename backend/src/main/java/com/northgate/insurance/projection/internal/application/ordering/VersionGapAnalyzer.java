package com.northgate.insurance.projection.internal.application.ordering;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Reports missing and incomplete versions between the checkpoint and the
 * highest staged version.
 */
public final class VersionGapAnalyzer {

    /** Upper bound of reported missing versions, against corrupt versions. */
    public static final int MAX_REPORTED = 100;

    public VersionGapReport analyze(
            long lastAppliedVersion,
            List<IntegrationEvent> stagedEvents,
            VersionCompletenessPolicyInterface policy) {

        Objects.requireNonNull(stagedEvents, "Staged events are required");
        Objects.requireNonNull(policy, "Completeness policy is required");

        TreeMap<Long, List<IntegrationEvent>> byVersion = new TreeMap<>();

        for (IntegrationEvent event : stagedEvents) {
            if (event.aggregateVersion() > lastAppliedVersion) {
                byVersion.computeIfAbsent(event.aggregateVersion(), version -> new ArrayList<>())
                        .add(event);
            }
        }

        if (byVersion.isEmpty()) {
            return VersionGapReport.none();
        }

        long highest = byVersion.lastKey();

        List<Long> missing = new ArrayList<>();
        List<Long> incomplete = new ArrayList<>();

        for (long version = lastAppliedVersion + 1;
                version <= highest && missing.size() < MAX_REPORTED;
                version++) {

            List<IntegrationEvent> events = byVersion.get(version);

            if (events == null) {
                missing.add(version);
            }
        }

        byVersion.forEach((version, events) -> {
            events.sort((left, right) -> Integer.compare(left.eventSequence(), right.eventSequence()));

            if (!policy.evaluate(version, events).isComplete()) {
                incomplete.add(version);
            }
        });

        return new VersionGapReport(missing, incomplete);
    }
}
