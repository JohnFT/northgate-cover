package com.northgate.simple.defaults.models.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "policies")
public class Policy {

    @Id
    private UUID id;
    private String policyNumber;
    private UUID quoteId;
    private String businessName;
    private String businessType;
    private String currency;
    private String marketId;
    private int marketVersion;
    private LocalDate startDate;
    private LocalDate endDate;
    private Instant issuedAt;
    private UUID issuedBy;
    private String issueReason;
    private String origin;
    /** Aggregate version: 1 at issue, +1 per endorsement, cancellation and withdrawal. */
    private long version = 1;

    protected Policy() {
    }

    public Policy(UUID id, String policyNumber, UUID quoteId, String businessName, String businessType,
            String currency, String marketId, int marketVersion, LocalDate startDate, LocalDate endDate,
            Instant issuedAt, UUID issuedBy, String issueReason, String origin) {
        this.id = id;
        this.policyNumber = policyNumber;
        this.quoteId = quoteId;
        this.businessName = businessName;
        this.businessType = businessType;
        this.currency = currency;
        this.marketId = marketId;
        this.marketVersion = marketVersion;
        this.startDate = startDate;
        this.endDate = endDate;
        this.issuedAt = issuedAt;
        this.issuedBy = issuedBy;
        this.issueReason = issueReason;
        this.origin = origin;
    }

    public long nextVersion() {
        return ++version;
    }

    public void syncVersion(long version) {
        this.version = Math.max(this.version, version);
    }

    public UUID id() { return id; }
    public String policyNumber() { return policyNumber; }
    public UUID quoteId() { return quoteId; }
    public String businessName() { return businessName; }
    public String businessType() { return businessType; }
    public String currency() { return currency; }
    public String marketId() { return marketId; }
    public int marketVersion() { return marketVersion; }
    public LocalDate startDate() { return startDate; }
    public LocalDate endDate() { return endDate; }
    public Instant issuedAt() { return issuedAt; }
    public UUID issuedBy() { return issuedBy; }
    public String issueReason() { return issueReason; }
    public String origin() { return origin; }
    public long version() { return version; }
}
