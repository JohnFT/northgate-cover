package com.northgate.insurance.quotation.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.northgate.insurance.quotation.internal.domain.enums.QuoteStatus;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification;
import com.northgate.insurance.rating.api.models.BusinessType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "quotes", schema = "write_model")
public class QuoteEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "business_name", nullable = false, updatable = false, length = 255)
    private String businessName;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_id_type", updatable = false, length = 10)
    private BusinessIdentification.Type businessIdType;

    @Column(name = "business_id_number", updatable = false, length = 20)
    private String businessIdNumber;

    public BusinessIdentification identification() {
        return businessIdType == null ? null : new BusinessIdentification(businessIdType, businessIdNumber);
    }

    @Column(name = "insured_value", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal insuredValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, updatable = false)
    private BusinessType businessType;

    @Column(name = "annual_premium", nullable = false, updatable = false)
    private BigDecimal annualPremium;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, updatable = false, length = 3, columnDefinition = "char(3)")
    private String currency;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expired_at", nullable = false, updatable = false)
    private Instant expiredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private QuoteStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private ReviewStatus reviewStatus;

    @Column(name = "market_id", nullable = false, updatable = false, length = 100)
    private String marketId;
    @Column(name = "market_version", nullable = false, updatable = false)
    private int marketVersion;

    @Column(name = "policy_id")
    private UUID policyId;

    @Column(name = "version", nullable = false)
    private long version;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    protected QuoteEntity() {
    }

    public QuoteEntity(UUID id, String businessName, BusinessIdentification identification, BusinessType businessType, BigDecimal insuredValue,
            BigDecimal annualPremium, String currency, LocalDate startDate, Instant createdAt,
            Instant expiredAt, QuoteStatus status, ReviewStatus reviewStatus, String marketId, int marketVersion,
            UUID policyId, long version) {
        this.id = id;
        this.businessName = businessName;
        if (identification != null) {
            businessIdType = identification.type();
            businessIdNumber = identification.number();
        }
        this.businessType = businessType;
        this.insuredValue = insuredValue;
        this.currency = currency;
        this.createdAt = createdAt;
        this.expiredAt = expiredAt;
        this.status = status;
        this.reviewStatus = reviewStatus;
        this.marketId = marketId;
        this.marketVersion = marketVersion;
        this.policyId = policyId;
        this.version = version;
        // persistenceVersion stays null on new entities: Hibernate treats an
        // assigned id with a non-null @Version as detached and initializes the
        // version itself on persist.
        this.annualPremium = annualPremium;
        this.startDate = startDate;
    }

    public void updateState(
            QuoteStatus status,
            ReviewStatus reviewStatus,
            UUID policyId,
            long version) {

        this.status = status;
        this.reviewStatus = reviewStatus;
        this.policyId = policyId;
        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public String getBusinessName() {
        return businessName;
    }

    public BigDecimal getInsuredValue() {
        return insuredValue;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiredAt() {
        return expiredAt;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public QuoteStatus getStatus() {
        return status;
    }

    public BusinessType getBusinessType() {
        return businessType;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getMarketId() {
        return marketId;
    }

    public int getMarketVersion() {
        return marketVersion;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public long getVersion() {
        return version;
    }

    public BigDecimal getAnnualPremium() {
        return annualPremium;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }
}
