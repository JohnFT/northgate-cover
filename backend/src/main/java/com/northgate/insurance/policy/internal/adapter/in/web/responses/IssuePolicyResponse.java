package com.northgate.insurance.policy.internal.adapter.in.web.responses;

import java.util.UUID;

public record IssuePolicyResponse(

        UUID policyId,

        long aggregateVersion

) {
}