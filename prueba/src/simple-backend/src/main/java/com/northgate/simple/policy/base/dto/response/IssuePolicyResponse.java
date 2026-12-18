package com.northgate.simple.policy.base.dto.response;

import java.util.UUID;

public record IssuePolicyResponse(UUID policyId, long aggregateVersion) {
}
