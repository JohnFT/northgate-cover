package com.northgate.simple.defaults.models.entity;

import java.io.Serializable;
import java.util.UUID;

/** Composite key of policy_versions. */
public record PolicyVersionId(UUID policyId, int versionNumber) implements Serializable {
}
