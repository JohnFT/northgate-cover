package com.northgate.insurance.rating.api.interfaces;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.Money;

public interface RatingServiceInterface {
    public Money calculatePremium(BusinessType businessType,
            InsuredValue insuredValue);

    public Money calculatePremium(BusinessType businessType, InsuredValue insuredValue,
            MarketConfiguration configuration);
}
