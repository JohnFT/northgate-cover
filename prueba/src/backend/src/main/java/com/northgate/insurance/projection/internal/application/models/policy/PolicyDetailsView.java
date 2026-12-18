package com.northgate.insurance.projection.internal.application.models.policy;

import java.util.List;
import java.util.UUID;

/**
 * Full policy view.
 *
 * @param latestCancellation nullable
 * @param versions           complete version history ordered by version number
 */
public record PolicyDetailsView(
        PolicySummaryView summary,
        String marketId,
        int marketVersion,
        UUID issuedBy,
        String issueReason,
        PolicyCancellationView latestCancellation,
        List<PolicyVersionRecord> versions) {

    public PolicyDetailsView {
        versions = List.copyOf(versions);
    }
}
