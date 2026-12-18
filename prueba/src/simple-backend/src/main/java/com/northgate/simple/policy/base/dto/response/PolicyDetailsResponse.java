package com.northgate.simple.policy.base.dto.response;

import java.util.List;
import java.util.UUID;

public record PolicyDetailsResponse(PolicySummaryResponse summary, String marketId, int marketVersion, UUID issuedBy,
        String issueReason, PolicyCancellationResponse latestCancellation, List<PolicyVersionResponse> versions) {
}
