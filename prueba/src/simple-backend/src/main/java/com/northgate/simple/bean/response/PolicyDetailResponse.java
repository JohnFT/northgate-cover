package com.northgate.simple.bean.response;

import java.util.List;

public record PolicyDetailResponse(PolicyResponse policy, List<PolicyVersionResponse> versions,
        CancellationResponse latestCancellation) {
}
