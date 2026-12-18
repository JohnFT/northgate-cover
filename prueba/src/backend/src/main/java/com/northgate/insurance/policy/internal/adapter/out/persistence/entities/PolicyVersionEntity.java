package com.northgate.insurance.policy.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;


import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity

@Table(name = "policy_versions", schema = "write_model")
public class PolicyVersionEntity {

    public Instant withdrawnAt;
    public UUID withdrawnBy;
    public String withdrawalReason;

    @EmbeddedId
    private PolicyVersionEntityId id;

    @Column(name = "insured_value", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal insuredValue;

    @Column(name = "annual_premium", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal annualPremium;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "effective_date", nullable = false, updatable = false)
    private LocalDate effectiveDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "reason", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String reason;

    protected PolicyVersionEntity() {
    }

    public PolicyVersionEntity(
            PolicyVersionEntityId id,
            BigDecimal insuredValue,
            BigDecimal annualPremium,
            String currency,
            LocalDate effectiveDate,
            Instant createdAt,
            UUID createdBy,
            String reason) {

        this.id = id;
        this.insuredValue = insuredValue;
        this.annualPremium = annualPremium;
        this.currency = currency;
        this.effectiveDate = effectiveDate;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.reason = reason;
    }

    public PolicyVersionEntityId getId() {
        return id;
    }

    public BigDecimal getInsuredValue() {
        return insuredValue;
    }

    public BigDecimal getAnnualPremium() {
        return annualPremium;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public String getReason() {
        return reason;
    }
}