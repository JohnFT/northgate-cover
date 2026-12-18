package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.util.List;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetailsView;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PolicyDetails", description = "Policy with its complete version history and latest cancellation. "
        + "Premium movements are served by GET /api/policies/{id}/movements (paginated).")
public record PolicyDetailsResponse(
        PolicySummaryResponse summary,
        @Schema(example = "EXERCISE_EUR") String marketId,
        @Schema(example = "1") int marketVersion,
        UUID issuedBy,
        String issueReason,
        @Schema(nullable = true) PolicyCancellationResponse latestCancellation,
        @Schema(description = "All versions ordered by version number") List<PolicyVersionResponse> versions) {

    public static PolicyDetailsResponse of(PolicyDetailsView view) {
        return new PolicyDetailsResponse(
                PolicySummaryResponse.of(view.summary()),
                view.marketId(),
                view.marketVersion(),
                view.issuedBy(),
                view.issueReason(),
                PolicyCancellationResponse.of(view.latestCancellation()),
                view.versions().stream().map(PolicyVersionResponse::of).toList());
    }
}
