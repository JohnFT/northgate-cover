package com.northgate.insurance.projection.internal.application.ordering;

import java.util.List;
import java.util.Objects;

import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.VersionCompleteness;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Completeness of an aggregate version (ADR 0004).
 *
 * <p>
 * <b>Schema 2 and later</b>: the envelope declares
 * {@code versionEventCount}. A version is
 * <ul>
 * <li>INVALID when its events mix schema 1 and counted schemas, declare
 * different counts, or a sequence exceeds the count; or, once complete, when
 * it does not hold exactly one lifecycle event, or the aggregate-opening
 * event is not at version 1 (or another lifecycle event is);</li>
 * <li>INCOMPLETE while fewer than {@code versionEventCount} events are
 * staged;</li>
 * <li>COMPLETE when exactly {@code versionEventCount} events are staged.
 * Staging allows one event per (version, sequence) slot and every sequence
 * is within 1..count, so the count of events implies sequences 1..count.</li>
 * </ul>
 * No producer-specific manifest is needed: which events a command emits
 * together is now part of the event stream itself.
 *
 * <p>
 * <b>Schema 1</b>: delegated unchanged to the legacy manifest policy.
 */
public final class DeclaredCountCompletenessPolicy implements VersionCompletenessPolicyInterface {

    private final VersionManifestCompletenessPolicy legacyPolicy;

    public DeclaredCountCompletenessPolicy(VersionManifestCompletenessPolicy legacyPolicy) {
        this.legacyPolicy = Objects.requireNonNull(legacyPolicy, "Legacy policy is required");
    }

    public static DeclaredCountCompletenessPolicy forQuotes() {
        return new DeclaredCountCompletenessPolicy(VersionManifestCompletenessPolicy.forQuotes());
    }

    public static DeclaredCountCompletenessPolicy forPolicies() {
        return new DeclaredCountCompletenessPolicy(VersionManifestCompletenessPolicy.forPolicies());
    }

    @Override
    public ProjectionConsumer consumer() {
        return legacyPolicy.consumer();
    }

    @Override
    public VersionCompleteness evaluate(long aggregateVersion, List<IntegrationEvent> events) {

        Objects.requireNonNull(events, "Events are required");

        if (events.isEmpty()) {
            return VersionCompleteness.incomplete("no event staged");
        }

        long counted = events.stream().filter(IntegrationEvent::declaresVersionEventCount).count();

        if (counted == 0) {
            return legacyPolicy.evaluate(aggregateVersion, events);
        }

        if (counted != events.size()) {
            return VersionCompleteness.invalid("version mixes schema 1 and counted events");
        }

        int declared = events.getFirst().versionEventCount();

        int lifecycleEvents = 0;
        ProjectedEventKind lifecycle = null;

        for (IntegrationEvent event : events) {

            if (event.aggregateVersion() != aggregateVersion) {
                return VersionCompleteness.invalid("event " + event.eventId()
                        + " belongs to version " + event.aggregateVersion());
            }

            if (event.versionEventCount() != declared) {
                return VersionCompleteness.invalid("events declare different version event counts ("
                        + declared + " and " + event.versionEventCount() + ")");
            }

            if (event.eventSequence() > declared) {
                return VersionCompleteness.invalid("sequence " + event.eventSequence()
                        + " exceeds the declared count " + declared);
            }

            ProjectedEventKind kind = ProjectedEventKind.resolve(consumer(), event);

            if (kind.isLifecycle()) {
                lifecycleEvents++;
                lifecycle = kind;
            }
        }

        if (lifecycleEvents > 1) {
            return VersionCompleteness.invalid("several lifecycle events in one version");
        }

        if (events.size() > declared) {
            return VersionCompleteness.invalid(events.size() + " events exceed the declared count " + declared);
        }

        if (events.size() < declared) {
            return VersionCompleteness.incomplete("awaiting " + (declared - events.size())
                    + " of " + declared + " events");
        }

        if (lifecycle == null) {
            return VersionCompleteness.invalid("complete version without a lifecycle event");
        }

        if ((aggregateVersion == 1) != (lifecycle == legacyPolicy.initialKind())) {
            return VersionCompleteness.invalid(lifecycle + " cannot be aggregate version " + aggregateVersion);
        }

        return VersionCompleteness.complete();
    }
}
