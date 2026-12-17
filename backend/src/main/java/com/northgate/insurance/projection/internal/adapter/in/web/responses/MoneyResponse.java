package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.math.BigDecimal;

import com.northgate.insurance.shared.Money;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Money", description = "Monetary amount with its ISO 4217 currency. Amounts are JSON numbers with the "
        + "currency's minor-unit scale (2 decimals for EUR) and must be handled as decimals, never as binary floats.")
public record MoneyResponse(
        @Schema(description = "Decimal amount", example = "2244.00") BigDecimal amount,
        @Schema(description = "ISO 4217 currency code", example = "EUR") String currency) {

    public static MoneyResponse of(Money money) {
        return money == null ? null : new MoneyResponse(money.amount(), money.currency().getCurrencyCode());
    }
}
