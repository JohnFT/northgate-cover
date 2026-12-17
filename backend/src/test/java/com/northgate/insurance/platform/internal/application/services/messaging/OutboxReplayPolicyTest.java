package com.northgate.insurance.platform.internal.application.services.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OutboxReplayPolicyTest {

    @Test
    void businessEventsAreReplayable() {
        assertThat(OutboxReplayPolicy.isReplayable("quote.quote.created", "UNROUTABLE: ...")).isTrue();
        assertThat(OutboxReplayPolicy.isReplayable("policy.premium.movements.registered", "timeout")).isTrue();
    }

    @Test
    void auditOnlyRoutesAreNeverReplayableEvenWithoutTheRetiredMarker() {
        assertThat(OutboxReplayPolicy.rejectionReason("user.user.created", "UNROUTABLE")).isPresent();
        assertThat(OutboxReplayPolicy.rejectionReason("identity.credentials.locked", "UNROUTABLE")).isPresent();
    }

    @Test
    void rowsRetiredByTheMigrationAreNeverReplayable() {
        assertThat(OutboxReplayPolicy.rejectionReason("quote.quote.created",
                "RETIRED_ROUTE: no consumer")).isPresent();
    }

    @Test
    void prefixMatchingDoesNotCatchSimilarBusinessRoutes() {
        assertThat(OutboxReplayPolicy.isReplayable("users-report.x.y", null)).isTrue();
        assertThat(OutboxReplayPolicy.isReplayable("policy.user.assigned", null)).isTrue();
    }
}
