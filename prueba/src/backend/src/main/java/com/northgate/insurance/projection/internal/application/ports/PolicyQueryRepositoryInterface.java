package com.northgate.insurance.projection.internal.application.ports;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetails;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySearchCriteria;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;

/** Read side of the policy read model. */
public interface PolicyQueryRepositoryInterface {

    Optional<PolicySummary> findSummary(UUID policyId);

    Optional<PolicySummary> findSummaryByPolicyNumber(String policyNumber);

    Optional<PolicyDetails> findDetails(UUID policyId);

    /** Complete version history ordered by version number. */
    List<PolicyVersionRecord> findVersions(UUID policyId);

    /** Version histories of several policies, keyed by policy id. */
    Map<UUID, List<PolicyVersionRecord>> findVersions(Collection<UUID> policyIds);

    /** Movement history in creation order (aggregate version, time, id). */
    ProjectionPage<PremiumMovementRecord> findMovements(
            UUID policyId,
            PageQuery page);

    /**
     * Newest issuance first. A status filter is evaluated for {@code asOf}.
     */
    ProjectionPage<PolicySummary> search(
            PolicySearchCriteria criteria,
            LocalDate asOf,
            PageQuery page);
}
