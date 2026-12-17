package com.northgate.insurance.policy.internal.adapter.out.persistence.entities;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class PolicyVersionEntityId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "policy_id", nullable = false, updatable = false)
    private UUID policyId;

    @Column(name = "version_number", nullable = false, updatable = false)
    private long versionNumber;

    protected PolicyVersionEntityId() {
    }

    public PolicyVersionEntityId(
            UUID policyId,
            long versionNumber) {

        this.policyId = Objects.requireNonNull(policyId);

        if (versionNumber < 1) {
            throw new IllegalArgumentException(
                    "Policy version number must be positive");
        }

        this.versionNumber = versionNumber;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public long getVersionNumber() {
        return versionNumber;
    }

    @Override
    public boolean equals(Object object) {

        if (this == object) {
            return true;
        }

        if (!(object instanceof PolicyVersionEntityId other)) {
            return false;
        }

        return versionNumber == other.versionNumber
                && Objects.equals(policyId, other.policyId);
    }

    @Override
    public int hashCode() {

        return Objects.hash(policyId, versionNumber);
    }

    @Override
    public String toString() {

        return policyId + ":" + versionNumber;
    }
}