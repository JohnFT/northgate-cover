package com.northgate.simple.policy.base.dto.response;

import java.util.List;

public record PolicyDetailResponse(PolicyResponse policy, List<PolicyVersionResponse> versions,
        CancellationResponse latestCancellation) {
}
