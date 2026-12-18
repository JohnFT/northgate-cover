package com.northgate.simple.defaults.beans.response;

/** Result of a policy command: the policy after the change and the movement it recorded. */
public record CommandResponse(PolicyResponse policy, MovementResponse movement) {
}
