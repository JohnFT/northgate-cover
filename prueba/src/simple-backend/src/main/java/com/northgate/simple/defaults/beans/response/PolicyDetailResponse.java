package com.northgate.simple.defaults.beans.response;

import java.util.List;

public record PolicyDetailResponse(PolicyResponse policy, List<PolicyVersionResponse> versions,
        CancellationResponse latestCancellation) {
}
