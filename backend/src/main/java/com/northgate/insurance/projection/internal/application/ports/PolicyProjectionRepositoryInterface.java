package com.northgate.insurance.projection.internal.application.ports;

import com.northgate.insurance.projection.internal.application.models.policy.IssuedPolicyProjection;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionChange;

/**
 * Write side of the policy read model. Each method writes one complete
 * aggregate version as one unit inside the caller's transaction:
 * summary, details, version history and movement history. History rows are
 * insert-only.
 */
public interface PolicyProjectionRepositoryInterface {

    void insertIssued(IssuedPolicyProjection issued);

    /**
     * @throws com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException
     *                               if the policy is not at the previous
     *                               aggregate version, its currency differs,
     *                               or the cancellation change contradicts
     *                               the stored cancellation
     */
    void applyVersion(PolicyVersionChange change);
}
