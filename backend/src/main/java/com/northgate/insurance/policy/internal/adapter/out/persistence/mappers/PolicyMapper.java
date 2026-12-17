package com.northgate.insurance.policy.internal.adapter.out.persistence.mappers;

import java.util.List;
import java.util.Objects;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.CancellationRequestEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyTerm;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.user.api.models.UserId;

public class PolicyMapper {

    private final PolicyVersionMapper policyVersionMapper;

    private final CancellationRequestMapper cancellationRequestMapper;

    private final MarketConfigurationProviderInterface marketConfigurationProvider;

    public PolicyMapper(
            PolicyVersionMapper policyVersionMapper,
            CancellationRequestMapper cancellationRequestMapper,
            MarketConfigurationProviderInterface marketConfigurationProvider) {

        this.policyVersionMapper = Objects.requireNonNull(policyVersionMapper);

        this.cancellationRequestMapper = Objects.requireNonNull(cancellationRequestMapper);

        this.marketConfigurationProvider = Objects.requireNonNull(marketConfigurationProvider);
    }

    private MarketConfiguration resolveMarketConfiguration(
            PolicyEntity entity) {

        MarketConfigurationId configurationId = new MarketConfigurationId(
                entity.getMarketId(),
                entity.getMarketVersion());

        return marketConfigurationProvider
                .getConfiguration(configurationId);
    }

    public Policy toDomain(
            PolicyEntity entity,
            List<PolicyVersionEntity> versionEntities,
            List<CancellationRequestEntity> cancellationEntities) {

        Objects.requireNonNull(entity);
        Objects.requireNonNull(versionEntities);
        Objects.requireNonNull(cancellationEntities);

        MarketConfiguration marketConfiguration = resolveMarketConfiguration(entity);

        BusinessInformation businessInformation = new BusinessInformation(
                entity.getBusinessName(),
                entity.getBusinessType());

        PolicyTerm policyTerm = new PolicyTerm(
                entity.getStartDate(),
                entity.getEndDate());

        List<PolicyVersion> versions = versionEntities.stream()
                .map(policyVersionMapper::toDomain)
                .toList();

        List<CancellationRequest> cancellations = cancellationEntities.stream()
                .map(cancellationRequestMapper::toDomain)
                .toList();

        return Policy.rehydrate(
                new PolicyId(entity.getId()),
                new PolicyNumber(entity.getPolicyNumber()),
                entity.getQuoteId(),
                businessInformation,
                policyTerm,
                marketConfiguration,
                entity.getIssuedAt(),
                new UserId(entity.getIssuedBy()),
                versions,
                cancellations,
                entity.getVersion());
    }

    public PolicyEntity toEntity(Policy policy) {

        Objects.requireNonNull(policy);

        BusinessInformation businessInformation = policy.getBusinessInformation();

        PolicyTerm policyTerm = policy.getPolicyTerm();

        MarketConfigurationId marketConfigurationId = policy.getMarketConfiguration().id();

        return new PolicyEntity(
                policy.getId().value(),
                policy.getPolicyNumber().value(),
                policy.getQuoteId(),
                businessInformation.name(),
                businessInformation.businessType(),
                policyTerm.startDate(),
                policyTerm.endDate(),
                marketConfigurationId.marketId(),
                marketConfigurationId.version(),
                policy.getIssuedAt(),
                policy.getIssuedBy().value(),
                policy.getVersion());
    }

    public void updateEntity(
            Policy policy,
            PolicyEntity entity) {

        Objects.requireNonNull(policy);
        Objects.requireNonNull(entity);

        if (!policy.getId().value().equals(entity.getId())) {

            throw new IllegalArgumentException(
                    "Policy identifiers do not match");
        }

        if (policy.getVersion() < entity.getVersion()) {

            throw new IllegalStateException(
                    "Cannot decrease policy aggregate version");
        }

        if (policy.getVersion() > entity.getVersion()) {

            entity.updateVersion(policy.getVersion());
        }
    }

}