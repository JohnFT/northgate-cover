package com.northgate.insurance.projection.internal.application.ordering;

import java.util.List;

/**
 * Versions after the checkpoint that block later staged versions.
 *
 * @param missingVersions    no event staged (bounded by
 *                           {@link VersionGapAnalyzer#MAX_REPORTED})
 * @param incompleteVersions some but not all events staged
 */
public record VersionGapReport(
        List<Long> missingVersions,
        List<Long> incompleteVersions) {

    public VersionGapReport {
        missingVersions = List.copyOf(missingVersions);
        incompleteVersions = List.copyOf(incompleteVersions);
    }

    public static VersionGapReport none() {
        return new VersionGapReport(List.of(), List.of());
    }
}
