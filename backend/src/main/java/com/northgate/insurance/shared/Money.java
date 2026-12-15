package com.northgate.insurance.shared;

import java.math.BigDecimal;
import java.util.Currency;

public record Money(BigDecimal amount,
                Currency currency) {
}
