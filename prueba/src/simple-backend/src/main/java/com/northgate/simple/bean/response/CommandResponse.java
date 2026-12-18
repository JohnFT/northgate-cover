package com.northgate.simple.bean.response;

/** Result of a policy command: the policy after the change and the movement it recorded. */
public record CommandResponse(PolicyResponse policy, MovementResponse movement) {
}
