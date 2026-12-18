package com.northgate.insurance.projection.internal.application.ordering;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.VersionCompleteness;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Used through {@link DeclaredCountCompletenessPolicy} for schema-1 versions
 * only; schema-2 versions declare their size in the envelope (ADR 0004).
 *
 * Legacy (schema 1) completeness from a manifest: each lifecycle event kind
 * maps to the set
 * of companion event kinds that the same command emits in the same
 * aggregate version.
 *
 * <p>
 * A version is COMPLETE when:
 * <ol>
 * <li>it contains exactly one lifecycle event, valid for its position
 * (the initial kind only at version 1, and only there);</li>
 * <li>it contains every companion of that lifecycle event, each once, and
 * nothing else;</li>
 * <li>its sequences are exactly 1..n (no gap).</li>
 * </ol>
 * Anything that can still become complete is INCOMPLETE; anything that can
 * never become complete (two lifecycle events, an unexpected kind, a
 * sequence beyond the manifest size) is INVALID.
 *
 * <p>
 * The number of events per version is not fixed: it is
 * {@code 1 + companions(lifecycle).size()} and is only known once the
 * lifecycle event has arrived.
 */
public final class VersionManifestCompletenessPolicy
        implements VersionCompletenessPolicyInterface {

    private final ProjectionConsumer consumer;

    private final ProjectedEventKind initialKind;

    private final Map<ProjectedEventKind, Set<ProjectedEventKind>> companions;

    public VersionManifestCompletenessPolicy(
            ProjectionConsumer consumer,
            ProjectedEventKind initialKind,
            Map<ProjectedEventKind, Set<ProjectedEventKind>> companions) {

        this.consumer = Objects.requireNonNull(consumer, "Consumer is required");
        this.initialKind = Objects.requireNonNull(initialKind, "Initial kind is required");

        Objects.requireNonNull(companions, "Companions are required");

        if (!companions.containsKey(initialKind)) {
            throw new IllegalArgumentException("The initial kind must be in the manifest");
        }

        var copy = new EnumMap<ProjectedEventKind, Set<ProjectedEventKind>>(ProjectedEventKind.class);

        companions.forEach((lifecycle, required) -> {
            if (lifecycle.consumer() != consumer || !lifecycle.isLifecycle()) {
                throw new IllegalArgumentException(lifecycle + " is not a lifecycle event of " + consumer);
            }

            for (ProjectedEventKind companion : required) {
                if (companion.consumer() != consumer || companion.isLifecycle()) {
                    throw new IllegalArgumentException(companion + " cannot be a companion");
                }
            }

            copy.put(lifecycle, required.isEmpty()
                    ? EnumSet.noneOf(ProjectedEventKind.class)
                    : EnumSet.copyOf(required));
        });

        this.companions = copy;
    }

    /** Quotes: one lifecycle event per version, no companions. */
    public static VersionManifestCompletenessPolicy forQuotes() {
        return new VersionManifestCompletenessPolicy(
                ProjectionConsumer.QUOTE_SUMMARY,
                ProjectedEventKind.QUOTE_CREATED,
                Map.of(
                        ProjectedEventKind.QUOTE_CREATED, Set.of(),
                        ProjectedEventKind.QUOTE_APPROVED, Set.of(),
                        ProjectedEventKind.QUOTE_REJECTED, Set.of(),
                        ProjectedEventKind.QUOTE_ISSUED, Set.of()));
    }

    /**
     * Policies: every command handler (issue, endorse, cancel, withdraw)
     * emits its lifecycle event followed by
     * {@code PolicyPremiumMovementsRegistered} in the same aggregate version.
     */
    public static VersionManifestCompletenessPolicy forPolicies() {
        Set<ProjectedEventKind> movements = Set.of(ProjectedEventKind.PREMIUM_MOVEMENTS_REGISTERED);

        return new VersionManifestCompletenessPolicy(
                ProjectionConsumer.POLICY_READ_MODEL,
                ProjectedEventKind.POLICY_ISSUED,
                Map.of(
                        ProjectedEventKind.POLICY_ISSUED, movements,
                        ProjectedEventKind.POLICY_ENDORSED, movements,
                        ProjectedEventKind.CANCELLATION_SCHEDULED, movements,
                        ProjectedEventKind.ENDORSEMENT_WITHDRAWN, movements,
                        ProjectedEventKind.CANCELLATION_WITHDRAWN, movements));
    }

    @Override
    public ProjectionConsumer consumer() {
        return consumer;
    }

    /** The lifecycle kind that opens an aggregate (version 1). */
    public ProjectedEventKind initialKind() {
        return initialKind;
    }

    @Override
    public VersionCompleteness evaluate(long aggregateVersion, List<IntegrationEvent> events) {

        Objects.requireNonNull(events, "Events are required");

        if (events.isEmpty()) {
            return VersionCompleteness.incomplete("no event staged");
        }

        List<ProjectedEventKind> kinds = new ArrayList<>(events.size());
        int maxSequence = 0;

        for (IntegrationEvent event : events) {
            if (event.aggregateVersion() != aggregateVersion) {
                return VersionCompleteness.invalid("event " + event.eventId()
                        + " belongs to version " + event.aggregateVersion());
            }

            kinds.add(ProjectedEventKind.resolve(consumer, event));
            maxSequence = Math.max(maxSequence, event.eventSequence());
        }

        List<ProjectedEventKind> lifecycle = kinds.stream()
                .filter(ProjectedEventKind::isLifecycle)
                .toList();

        if (lifecycle.size() > 1) {
            return VersionCompleteness.invalid("several lifecycle events: " + lifecycle);
        }

        if (kinds.stream().distinct().count() != kinds.size()) {
            return VersionCompleteness.invalid("repeated event kind: " + kinds);
        }

        if (!lifecycle.isEmpty()) {
            ProjectedEventKind primary = lifecycle.getFirst();
            Set<ProjectedEventKind> required = companions.get(primary);

            if (required == null) {
                return VersionCompleteness.invalid(primary + " is not in the manifest");
            }

            if ((aggregateVersion == 1) != (primary == initialKind)) {
                return VersionCompleteness.invalid(primary + " cannot be aggregate version " + aggregateVersion);
            }

            int expectedSize = 1 + required.size();

            for (ProjectedEventKind kind : kinds) {
                if (kind != primary && !required.contains(kind)) {
                    return VersionCompleteness.invalid(kind + " is not emitted with " + primary);
                }
            }

            if (maxSequence > expectedSize) {
                return VersionCompleteness.invalid("sequence " + maxSequence
                        + " exceeds the " + expectedSize + " events of " + primary);
            }

            if (!kinds.containsAll(required)) {
                return VersionCompleteness.incomplete("awaiting " + missing(required, kinds));
            }
        } else {
            int largestManifest = 1 + companions.values().stream().mapToInt(Set::size).max().orElse(0);

            if (maxSequence > largestManifest) {
                return VersionCompleteness.invalid("sequence " + maxSequence + " exceeds any manifest");
            }
        }

        for (int index = 0; index < events.size(); index++) {
            if (events.get(index).eventSequence() != index + 1) {
                return VersionCompleteness.incomplete("sequence gap: missing " + (index + 1));
            }
        }

        if (lifecycle.isEmpty()) {
            return VersionCompleteness.incomplete("awaiting the lifecycle event");
        }

        return VersionCompleteness.complete();
    }

    private static Set<ProjectedEventKind> missing(
            Set<ProjectedEventKind> required,
            List<ProjectedEventKind> present) {

        EnumSet<ProjectedEventKind> missing = EnumSet.copyOf(required);
        present.forEach(missing::remove);
        return missing;
    }
}
