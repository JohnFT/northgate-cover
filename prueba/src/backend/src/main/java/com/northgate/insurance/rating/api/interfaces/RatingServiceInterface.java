package com.northgate.insurance.rating.api.interfaces;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.PremiumBreakdown;
import com.northgate.insurance.shared.Money;

public interface RatingServiceInterface {
    PremiumBreakdown calculatePremiumBreakdown(BusinessType businessType, InsuredValue insuredValue,
            MarketConfiguration market);

    public Money calculatePremium(BusinessType businessType,
            InsuredValue insuredValue);

    public Money calculatePremium(BusinessType businessType, InsuredValue insuredValue,
            MarketConfiguration configuration);
}
