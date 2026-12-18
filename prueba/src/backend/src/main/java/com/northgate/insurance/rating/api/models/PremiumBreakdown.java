package com.northgate.insurance.rating.api.models;

import java.math.BigDecimal;
import com.northgate.insurance.shared.Money;

public record PremiumBreakdown(BigDecimal basePremium, BigDecimal riskLoading,
        BigDecimal minimumPremiumAdjustment, Money annualPremium, boolean riskLoadingApplied) {}
