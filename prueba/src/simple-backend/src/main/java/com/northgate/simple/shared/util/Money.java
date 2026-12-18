package com.northgate.simple.shared.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money rounding used everywhere: 2 decimals, HALF_UP. */
public final class Money {

    private Money() {
    }

    public static BigDecimal round(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
