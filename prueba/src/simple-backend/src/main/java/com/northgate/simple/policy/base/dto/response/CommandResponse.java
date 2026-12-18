package com.northgate.simple.policy.base.dto.response;

/** Result of a policy command: the policy after the change and the movement it recorded. */
public record CommandResponse(PolicyResponse policy, PolicyMovementResponse movement) {
}
