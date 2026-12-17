package com.northgate.insurance.policy.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.rating.api.models.BusinessType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "policies", schema = "write_model")
public class PolicyEntity {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_number", nullable = false, unique = true, updatable = false, length = 40)
    private String policyNumber;

    @Column(name = "quote_id", nullable = false, unique = true, updatable = false)
    private UUID quoteId;

    @Column(name = "business_name", nullable = false, updatable = false, length = 255)
    private String businessName;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, updatable = false, length = 30)
    private BusinessType businessType;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false, updatable = false)
    private LocalDate endDate;

    @Column(name = "market_id", nullable = false, updatable = false, length = 100)
    private String marketId;

    @Column(name = "market_version", nullable = false, updatable = false)
    private int marketVersion;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "issued_by", nullable = false, updatable = false)
    private UUID issuedBy;

    @Column(name = "version", nullable = false)
    private long version;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    protected PolicyEntity() {
    }

    public PolicyEntity(
            UUID id,
            String policyNumber,
            UUID quoteId,
            String businessName,
            BusinessType businessType,
            LocalDate startDate,
            LocalDate endDate,
            String marketId,
            int marketVersion,
            Instant issuedAt,
            UUID issuedBy,
            long version) {

        this.id = id;
        this.policyNumber = policyNumber;
        this.quoteId = quoteId;
        this.businessName = businessName;
        this.businessType = businessType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.marketId = marketId;
        this.marketVersion = marketVersion;
        this.issuedAt = issuedAt;
        this.issuedBy = issuedBy;
        this.version = version;
    }

    public void updateVersion(long version) {

        if (version <= this.version) {
            throw new IllegalArgumentException(
                    "Policy version must increase");
        }

        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public String getPolicyNumber() {
        return policyNumber;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public String getBusinessName() {
        return businessName;
    }

    public BusinessType getBusinessType() {
        return businessType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public String getMarketId() {
        return marketId;
    }

    public int getMarketVersion() {
        return marketVersion;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public UUID getIssuedBy() {
        return issuedBy;
    }

    public long getVersion() {
        return version;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }
}