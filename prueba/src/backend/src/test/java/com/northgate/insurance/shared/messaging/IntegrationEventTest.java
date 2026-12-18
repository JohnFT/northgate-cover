package com.northgate.insurance.shared.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class IntegrationEventTest {

    private static IntegrationEvent event(int schema, int sequence, Integer count) {
        return new IntegrationEvent(UUID.randomUUID(), "PolicyIssued", schema, "POLICY", UUID.randomUUID(), 1,
                sequence, count, Instant.parse("2027-01-01T00:00:00Z"), UUID.randomUUID(), UUID.randomUUID(),
                "policy.policy.issued", "{}");
    }

    @Test
    void schemaOneEventsAreSealedWithoutACount() {
        var legacy = event(1, 1, null);
        assertThat(legacy.isSealed()).isTrue();
        assertThat(legacy.declaresVersionEventCount()).isFalse();
    }

    @Test
    void schemaTwoEventsAreSealedOnlyOnceTheCountIsDeclared() {
        var unsealed = event(2, 2, null);
        assertThat(unsealed.isSealed()).isFalse();

        var sealed = unsealed.withVersionEventCount(2);
        assertThat(sealed.isSealed()).isTrue();
        assertThat(sealed.versionEventCount()).isEqualTo(2);
        assertThat(sealed.eventId()).isEqualTo(unsealed.eventId());
    }

    @Test
    void countIsValidatedAgainstSchemaAndSequence() {
        assertThatThrownBy(() -> event(1, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> event(2, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> event(2, 3, 2)).isInstanceOf(IllegalArgumentException.class);
        assertThat(event(2, 2, 2).versionEventCount()).isEqualTo(2);
    }
}
