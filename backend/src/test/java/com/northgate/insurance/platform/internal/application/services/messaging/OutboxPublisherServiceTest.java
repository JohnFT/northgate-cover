package com.northgate.insurance.platform.internal.application.services.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.platform.internal.application.models.messaging.ClaimedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.FailedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationResult;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;
import com.northgate.insurance.platform.internal.application.models.messaging.ReplayedOutboxMessage;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventPublisherInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Outcome handling of one publication cycle, with in-memory fakes. */
class OutboxPublisherServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");

    private final FakeRepository repository = new FakeRepository();

    private final List<String> metrics = new ArrayList<>();

    private OutboxPublisherService service(IntegrationEventPublisherInterface publisher, int maxAttempts) {
        return new OutboxPublisherService(repository, publisher,
                new RetryBackoffPolicy(Duration.ofSeconds(1), Duration.ofSeconds(8), () -> 0.0),
                new RecordingMetrics(), 10, maxAttempts, Duration.ofSeconds(30),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void confirmedMessagesArePublished() {
        repository.add(event(), 1);
        int handled = service(event -> PublicationResult.confirmed(), 5).publishPending();

        assertThat(handled).isEqualTo(1);
        assertThat(repository.transitions).containsExactly("PUBLISHED");
    }

    @Test
    void retryableFailuresAreRescheduledWithBackoffUntilAttemptsAreExhausted() {
        repository.add(event(), 2);
        repository.add(event(), 5);

        service(event -> PublicationResult.failure(PublicationStatus.TIMEOUT, "no confirm"), 5).publishPending();

        assertThat(repository.transitions).containsExactly("RETRY:PT1S", "FAILED"); // attempt 2: ceiling 2 s, jitter 0 → 1 s
        assertThat(metrics).contains("retry", "failed:attempts_exhausted");
    }

    @Test
    void serializationErrorsFailImmediately() {
        repository.add(event(), 1);
        service(event -> PublicationResult.failure(PublicationStatus.SERIALIZATION_ERROR, "bad"), 5)
                .publishPending();
        assertThat(repository.transitions).containsExactly("FAILED");
    }

    @Test
    void publisherExceptionsAreTreatedAsTransportErrors() {
        repository.add(event(), 1);
        service(event -> {
            throw new IllegalStateException("connection reset");
        }, 5).publishPending();
        assertThat(repository.transitions).containsExactly("RETRY:PT0.5S"); // ceiling 1 s, jitter 0
        assertThat(repository.lastError).startsWith("TRANSPORT_ERROR");
    }

    @Test
    void interruptionStopsTheCycleAndLeavesTheLeaseToExpire() {
        repository.add(event(), 1);
        repository.add(event(), 1);

        int handled = service(event -> PublicationResult.failure(PublicationStatus.INTERRUPTED, "stop"), 5)
                .publishPending();

        assertThat(Thread.interrupted()).isTrue();
        assertThat(handled).isEqualTo(1);
        assertThat(repository.transitions).isEmpty();
    }

    @Test
    void stopSignalPreventsFurtherClaims() {
        repository.add(event(), 1);
        int handled = service(event -> PublicationResult.confirmed(), 5).publishPending(() -> false);
        assertThat(handled).isZero();
        assertThat(repository.claims).isZero();
    }

    @Test
    void claimsAreBoundedByTheCycleStart() {
        repository.add(event(), 1);
        service(event -> PublicationResult.confirmed(), 5).publishPending();
        assertThat(repository.dueBy).isEqualTo(NOW);
    }

    private static IntegrationEvent event() {
        return new IntegrationEvent(UUID.randomUUID(), "QuoteCreated", 2, "QUOTE", UUID.randomUUID(), 1, 1, 1, NOW,
                UUID.randomUUID(), UUID.randomUUID(), "quote.quote.created", "{}");
    }

    private final class RecordingMetrics implements OutboxMetricsInterface {
        @Override
        public void recordPublication(PublicationStatus status, Duration latency) {
            metrics.add("publication:" + status);
        }

        @Override
        public void recordRetryScheduled() {
            metrics.add("retry");
        }

        @Override
        public void recordFailed(String reason) {
            metrics.add("failed:" + reason);
        }

        @Override
        public void recordOwnershipLost(String transition) {
            metrics.add("lost:" + transition);
        }

        @Override
        public void recordExhaustedRecovered(int count) {
            metrics.add("exhausted:" + count);
        }

        @Override
        public void recordReplay() {
            metrics.add("replay");
        }

        @Override
        public void updateStatistics(OutboxStatistics statistics) {
        }
    }

    private static final class FakeRepository implements OutboxPublicationRepositoryInterface {

        private final Deque<ClaimedOutboxMessage> available = new ArrayDeque<>();

        private final List<String> transitions = new ArrayList<>();

        private String lastError;

        private int claims;

        private Instant dueBy;

        void add(IntegrationEvent event, int attemptsAfterClaim) {
            available.add(new ClaimedOutboxMessage(event, UUID.randomUUID(), attemptsAfterClaim,
                    NOW.plusSeconds(30)));
        }

        @Override
        public Optional<ClaimedOutboxMessage> claimNext(Duration lease, int maxAttempts, Instant dueBy) {
            this.dueBy = dueBy;
            claims++;
            return Optional.ofNullable(available.poll());
        }

        @Override
        public boolean markAsPublished(UUID eventId, UUID claimToken) {
            return transitions.add("PUBLISHED");
        }

        @Override
        public boolean scheduleRetry(UUID eventId, UUID claimToken, Duration retryDelay, String error) {
            lastError = error;
            return transitions.add("RETRY:" + retryDelay);
        }

        @Override
        public boolean markAsFailed(UUID eventId, UUID claimToken, String error) {
            lastError = error;
            return transitions.add("FAILED");
        }

        @Override
        public int failExhaustedMessages(int maxAttempts, int batchSize) {
            return 0;
        }

        @Override
        public Optional<ReplayedOutboxMessage> replayFailed(UUID eventId) {
            return Optional.empty();
        }

        @Override
        public Optional<FailedOutboxMessage> lockFailed(UUID eventId) {
            return Optional.empty();
        }

        @Override
        public List<FailedOutboxMessage> findFailed(int limit) {
            return List.of();
        }

        @Override
        public OutboxStatistics statistics() {
            return OutboxStatistics.empty();
        }
    }
}
