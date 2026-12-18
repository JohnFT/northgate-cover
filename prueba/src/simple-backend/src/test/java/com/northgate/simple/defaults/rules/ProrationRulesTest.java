package com.northgate.simple.defaults.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class ProrationRulesTest {

    @Test
    void termIsOneYearMinusOneDayAndCountsLeapDays() {
        var start = LocalDate.of(2027, 6, 1);
        var end = ProrationRules.termEnd(start);
        assertThat(end).isEqualTo(LocalDate.of(2028, 5, 31));
        assertThat(ProrationRules.termDays(start, end)).isEqualTo(366);
        assertThat(ProrationRules.termDays(LocalDate.of(2026, 12, 18), LocalDate.of(2027, 12, 17))).isEqualTo(365);
    }

    @Test
    void remainingDaysIncludeBothEnds() {
        var end = LocalDate.of(2027, 12, 17);
        assertThat(ProrationRules.remainingDays(LocalDate.of(2027, 1, 1), end)).isEqualTo(351);
        assertThat(ProrationRules.remainingDays(end, end)).isEqualTo(1);
    }

    @Test
    void prorateRoundsHalfUp() {
        assertThat(ProrationRules.prorate(new BigDecimal("-258.00"), 351, 365)).isEqualByComparingTo("-248.10");
        assertThat(ProrationRules.prorate(new BigDecimal("100"), 1, 3)).isEqualByComparingTo("33.33");
        assertThat(ProrationRules.prorate(new BigDecimal("100"), 2, 3)).isEqualByComparingTo("66.67");
    }
}
