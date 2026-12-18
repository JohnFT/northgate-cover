package com.northgate.insurance.policy.internal.adapter.out.persistence.mappers;

import java.util.Currency;
import java.util.Objects;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntityId;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

public class PolicyVersionMapper {

    public PolicyVersion toDomain(
            PolicyVersionEntity entity) {

        Objects.requireNonNull(entity);

        Currency currency = Currency.getInstance(entity.getCurrency());

        InsuredValue insuredValue = InsuredValue.of(
                entity.getInsuredValue(),
                currency);

        Money annualPremium = new Money(
                entity.getAnnualPremium(),
                currency);

        return new PolicyVersion(
                entity.getId().getVersionNumber(),
                insuredValue,
                annualPremium,
                entity.getEffectiveDate(),
                entity.getCreatedAt(),
                new UserId(entity.getCreatedBy()),
                entity.getReason(), entity.withdrawnAt, entity.withdrawnBy == null ? null : new UserId(entity.withdrawnBy), entity.withdrawalReason);
    }

    public PolicyVersionEntity toEntity(
            PolicyId policyId,
            PolicyVersion policyVersion) {

        Objects.requireNonNull(policyId);
        Objects.requireNonNull(policyVersion);

        PolicyVersionEntityId id = new PolicyVersionEntityId(
                policyId.value(),
                policyVersion.versionNumber());

        return new PolicyVersionEntity(
                id,
                policyVersion.insuredValue().amount(),
                policyVersion.annualPremium().amount(),
                policyVersion.annualPremium()
                        .currency().getCurrencyCode(),
                policyVersion.effectiveDate(),
                policyVersion.createdAt(),
                policyVersion.createdBy().value(),
                policyVersion.reason());
    }
}