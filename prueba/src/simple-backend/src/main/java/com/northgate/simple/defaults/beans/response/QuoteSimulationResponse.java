package com.northgate.simple.defaults.beans.response;

import com.northgate.simple.defaults.models.PremiumBreakdown;

public record QuoteSimulationResponse(String marketId, int marketVersion, String currency, PremiumBreakdown premium) {
}
