package com.northgate.simple.policy.common.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;



import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** A contractual version of a policy. Only withdrawal metadata may change. */
@Entity

@IdClass(PolicyVersionId.class)
@Table(name = "policy_versions")
public class PolicyVersion {

    @Id
    private UUID policyId;
    @Id
    private int versionNumber;
    private BigDecimal insuredValue;
    private BigDecimal annualPremium;
    private LocalDate effectiveDate;
    private String reason;
    private Instant createdAt;
    private UUID createdBy;
    private long aggregateVersion = 1;

    private Instant withdrawnAt;
    private UUID withdrawnBy;
    private String withdrawalReason;

    public void withdraw(Instant at, UUID by, String reason) {
        if (withdrawnAt == null) {
            this.withdrawnAt = at;
            this.withdrawnBy = by;
            this.withdrawalReason = reason;
        }
    }

    public Instant withdrawnAt() { return withdrawnAt; }
    public UUID withdrawnBy() { return withdrawnBy; }
    public String withdrawalReason() { return withdrawalReason; }

    protected PolicyVersion() {
    }

    public PolicyVersion(UUID policyId, int versionNumber, BigDecimal insuredValue, BigDecimal annualPremium,
            LocalDate effectiveDate, String reason, Instant createdAt, UUID createdBy) {
        this.policyId = policyId;
        this.versionNumber = versionNumber;
        this.insuredValue = insuredValue;
        this.annualPremium = annualPremium;
        this.effectiveDate = effectiveDate;
        this.reason = reason;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
    }

    /** Set before saving: the policy's aggregate version that created this version. */
    public PolicyVersion atAggregateVersion(long aggregateVersion) {
        this.aggregateVersion = aggregateVersion;
        return this;
    }

    public UUID policyId() { return policyId; }
    public int versionNumber() { return versionNumber; }
    public BigDecimal insuredValue() { return insuredValue; }
    public BigDecimal annualPremium() { return annualPremium; }
    public LocalDate effectiveDate() { return effectiveDate; }
    public String reason() { return reason; }
    public Instant createdAt() { return createdAt; }
    public UUID createdBy() { return createdBy; }
    public long aggregateVersion() { return aggregateVersion; }
}
