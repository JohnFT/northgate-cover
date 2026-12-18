package com.northgate.simple.quotation.common.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "quotes")
public class Quote {

    @Id
    private UUID id;
    private String businessName;
    private String businessIdType;
    private String businessIdNumber;
    private String businessType;
    private BigDecimal insuredValue;
    private BigDecimal annualPremium;
    private String currency;
    private String marketId;
    private int marketVersion;
    private LocalDate startDate;
    private String status;
    private String reviewStatus;
    private Instant reviewedAt;
    private UUID reviewedBy;
    private String reviewReason;
    private String reason;
    private Instant createdAt;
    private UUID createdBy;
    private Instant expiresAt;
    private UUID policyId;
    private Instant issuedAt;
    private String origin;
    /** Aggregate version, numbered like the main backend (not JPA optimistic locking). */
    private long version = 1;

    protected Quote() {
    }

    public Quote(UUID id, String businessName, String businessIdType, String businessIdNumber, String businessType,
            BigDecimal insuredValue, BigDecimal annualPremium, String currency, String marketId, int marketVersion,
            LocalDate startDate, String status, String reviewStatus, Instant reviewedAt, UUID reviewedBy,
            String reviewReason, String reason, Instant createdAt, UUID createdBy, Instant expiresAt, UUID policyId,
            String origin) {
        this.id = id;
        this.businessName = businessName;
        this.businessIdType = businessIdType;
        this.businessIdNumber = businessIdNumber;
        this.businessType = businessType;
        this.insuredValue = insuredValue;
        this.annualPremium = annualPremium;
        this.currency = currency;
        this.marketId = marketId;
        this.marketVersion = marketVersion;
        this.startDate = startDate;
        this.status = status;
        this.reviewStatus = reviewStatus;
        this.reviewedAt = reviewedAt;
        this.reviewedBy = reviewedBy;
        this.reviewReason = reviewReason;
        this.reason = reason;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.expiresAt = expiresAt;
        this.policyId = policyId;
        this.origin = origin;
    }

    public void review(String reviewStatus, Instant at, UUID by, String reason) {
        this.reviewStatus = reviewStatus;
        this.reviewedAt = at;
        this.reviewedBy = by;
        this.reviewReason = reason;
    }

    public void markIssued(UUID policyId, Instant at) {
        this.status = "ISSUED";
        this.policyId = policyId;
        this.issuedAt = at;
    }

    public long nextVersion() {
        return ++version;
    }

    /** Imported events carry the version of the main backend. */
    public void syncVersion(long version) {
        this.version = Math.max(this.version, version);
    }

    public UUID id() { return id; }
    public String businessName() { return businessName; }
    public String businessIdType() { return businessIdType; }
    public String businessIdNumber() { return businessIdNumber; }
    public String businessType() { return businessType; }
    public BigDecimal insuredValue() { return insuredValue; }
    public BigDecimal annualPremium() { return annualPremium; }
    public String currency() { return currency; }
    public String marketId() { return marketId; }
    public int marketVersion() { return marketVersion; }
    public LocalDate startDate() { return startDate; }
    public String status() { return status; }
    public String reviewStatus() { return reviewStatus; }
    public Instant reviewedAt() { return reviewedAt; }
    public UUID reviewedBy() { return reviewedBy; }
    public String reviewReason() { return reviewReason; }
    public String reason() { return reason; }
    public Instant createdAt() { return createdAt; }
    public UUID createdBy() { return createdBy; }
    public Instant expiresAt() { return expiresAt; }
    public UUID policyId() { return policyId; }
    public Instant issuedAt() { return issuedAt; }
    public String origin() { return origin; }
    public long version() { return version; }
}
