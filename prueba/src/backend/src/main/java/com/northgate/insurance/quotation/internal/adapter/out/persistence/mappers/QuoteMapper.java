package com.northgate.insurance.quotation.internal.adapter.out.persistence.mappers;

import java.util.Currency;
import java.util.Objects;

import com.northgate.insurance.quotation.internal.adapter.out.persistence.entities.QuoteEntity;
import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteValidity;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.Money;

public class QuoteMapper {

    private final MarketConfigurationProviderInterface marketConfigurationProvider;

    public QuoteMapper(MarketConfigurationProviderInterface marketConfigurationProvider) {

        this.marketConfigurationProvider = Objects.requireNonNull(marketConfigurationProvider);
    }

    public Quote toDomain(QuoteEntity entity) {
        Objects.requireNonNull(entity);
        var currency = Currency.getInstance(entity.getCurrency());

        var marketConfigurationId = new MarketConfigurationId(entity.getMarketId(), entity.getMarketVersion());

        var marketConfiguration = marketConfigurationProvider.getConfiguration(marketConfigurationId);

        if (!currency.equals(marketConfiguration.currency())) {
            throw new IllegalArgumentException("Quote currency does not match market configuration.");
        }

        var businessInfomation = new BusinessInformation(entity.getBusinessName(), entity.getBusinessType(), entity.identification());

        var insuredValue = InsuredValue.of(entity.getInsuredValue(), currency);

        var annualPremium = new Money(entity.getAnnualPremium(), currency);

        var validity = new QuoteValidity(entity.getCreatedAt(), entity.getExpiredAt());

        return Quote.rehydrate(new QuoteId(entity.getId()), businessInfomation, insuredValue, annualPremium,
                entity.getStartDate(), validity, marketConfiguration, entity.getStatus(), entity.getReviewStatus(),
                entity.getPolicyId(), entity.getVersion());
    }

    public QuoteEntity toEntity(Quote quote) {

        Objects.requireNonNull(quote);

        var businessInformation = quote.getBusinessInformation();
        var validity = quote.getValidity();
        var marketConfiguration = quote.getMarketConfiguration();

        return new QuoteEntity(
                quote.getId().value(),
                businessInformation.name(), businessInformation.identification(),
                businessInformation.businessType(),
                quote.getInsuredValue().amount(),
                quote.getAnnualPremium().amount(),
                quote.getAnnualPremium().currency().getCurrencyCode(),
                quote.getStartDate(),
                validity.createdAt(),
                validity.expiredAt(),
                quote.getStatus(),
                quote.getReviewStatus(),
                marketConfiguration.id().marketId(),
                marketConfiguration.id().version(),
                quote.getPolicyId(),
                quote.getVersion());
    }

    public void updateEntity(
            Quote quote,
            QuoteEntity entity) {

        Objects.requireNonNull(quote);
        Objects.requireNonNull(entity);

        if (!quote.getId().value().equals(entity.getId())) {
            throw new IllegalArgumentException(
                    "Quote and entity identifiers do not match.");
        }

        entity.updateState(
                quote.getStatus(),
                quote.getReviewStatus(),
                quote.getPolicyId(),
                quote.getVersion());
    }
}
