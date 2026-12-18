package com.northgate.simple.bean.response;

import com.northgate.simple.bean.model.PremiumBreakdown;

public record QuoteSimulationResponse(String marketId, int marketVersion, String currency, PremiumBreakdown premium) {
}
