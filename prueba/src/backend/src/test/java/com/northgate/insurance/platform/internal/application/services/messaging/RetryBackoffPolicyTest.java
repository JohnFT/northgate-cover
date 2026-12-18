package com.northgate.insurance.platform.internal.application.services.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class RetryBackoffPolicyTest {

    @Test
    void ceilingDoublesPerAttemptAndIsCappedWithoutOverflow() {
        var policy = new RetryBackoffPolicy(Duration.ofSeconds(1), Duration.ofSeconds(60), () -> 1.0);

        assertThat(policy.ceilingMillis(1)).isEqualTo(1_000);
        assertThat(policy.ceilingMillis(2)).isEqualTo(2_000);
        assertThat(policy.ceilingMillis(6)).isEqualTo(32_000);
        assertThat(policy.ceilingMillis(7)).isEqualTo(60_000);
        assertThat(policy.ceilingMillis(Integer.MAX_VALUE)).isEqualTo(60_000);
    }

    @Test
    void equalJitterKeepsTheDelayBetweenHalfAndTheFullCeiling() {
        var low = new RetryBackoffPolicy(Duration.ofSeconds(1), Duration.ofSeconds(60), () -> 0.0);
        var high = new RetryBackoffPolicy(Duration.ofSeconds(1), Duration.ofSeconds(60), () -> 0.999_999);

        assertThat(low.delayAfter(3)).isEqualTo(Duration.ofSeconds(2));
        assertThat(high.delayAfter(3)).isBetween(Duration.ofMillis(3_999), Duration.ofSeconds(4));
        assertThat(low.delayAfter(1)).isPositive();
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new RetryBackoffPolicy(Duration.ZERO, Duration.ofSeconds(1), () -> 0.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetryBackoffPolicy(Duration.ofSeconds(2), Duration.ofSeconds(1), () -> 0.5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
