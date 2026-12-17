package com.northgate.insurance.projection.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.application.models.InboxDisposition;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.ReadModelPostgres;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Inbox: database-enforced deduplication, concurrency and rollback. */
@Testcontainers
class ProcessedEventRepositoryAdapterTest {

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    private static final ProjectionConsumer CONSUMER = ProjectionConsumer.POLICY_READ_MODEL;

    private ReadModelPostgres db;

    private IntegrationEvent event;

    @BeforeEach
    void setUp() {
        db = ReadModelPostgres.get();
        db.reset();
        event = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000001")
                .issue(NOW, "100000.00", "1200.00").lifecycle();
    }

    @Test
    void registersOnceAndReportsDuplicates() {
        var inbox = db.processedEvents();

        Boolean first = db.readCommitted().execute(s -> inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW));
        Boolean second = db.readCommitted().execute(s -> inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW));

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(inbox.contains(CONSUMER, event.eventId())).isTrue();
        assertThat(db.count("processed_events")).isEqualTo(1);
    }

    @Test
    void deduplicatesPerLogicalConsumer() {
        var inbox = db.processedEvents();

        db.readCommitted().executeWithoutResult(s -> {
            assertThat(inbox.register(ProjectionConsumer.POLICY_READ_MODEL, event, InboxDisposition.ACCEPTED, NOW))
                    .isTrue();
            assertThat(inbox.register(ProjectionConsumer.QUOTE_SUMMARY, event, InboxDisposition.ACCEPTED, NOW))
                    .isTrue();
        });

        assertThat(db.count("processed_events")).isEqualTo(2);
    }

    @Test
    void preservesEnvelopeMetadataForDiagnostics() {
        db.readCommitted().executeWithoutResult(
                s -> db.processedEvents().register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW));

        var row = db.jdbc().queryForMap(
                "SELECT * FROM read_model.processed_events WHERE event_id = ?", event.eventId());

        assertThat(row.get("consumer_name")).isEqualTo(CONSUMER.consumerName());
        assertThat(row.get("event_type")).isEqualTo("PolicyIssued");
        assertThat(row.get("aggregate_type")).isEqualTo("POLICY");
        assertThat(row.get("aggregate_version")).isEqualTo(1L);
        assertThat(row.get("event_sequence")).isEqualTo(1);
        assertThat(row.get("routing_key")).isEqualTo("policy.policy.issued");
        assertThat(row.get("correlation_id")).isEqualTo(event.correlationId());
        assertThat(row.get("causation_id")).isEqualTo(event.causationId());
        assertThat(row.get("disposition")).isEqualTo("ACCEPTED");
    }

    @Test
    void refusesToWriteOutsideATransaction() {
        assertThatThrownBy(() -> db.processedEvents().register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rolledBackRegistrationDoesNotMarkTheEventAsProcessed() {
        var inbox = db.processedEvents();

        db.readCommitted().executeWithoutResult(status -> {
            assertThat(inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(inbox.contains(CONSUMER, event.eventId())).isFalse();

        Boolean retried = db.readCommitted().execute(s -> inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW));
        assertThat(retried).isTrue();
    }

    @Test
    void concurrentDuplicateDeliveriesRegisterExactlyOnce() throws Exception {
        int deliveries = 16;
        var inbox = db.processedEvents();
        var barrier = new CyclicBarrier(deliveries);
        ExecutorService executor = Executors.newFixedThreadPool(deliveries);

        try {
            List<Future<Boolean>> results = new ArrayList<>();

            for (int i = 0; i < deliveries; i++) {
                results.add(executor.submit(() -> db.readCommitted().execute(status -> {
                    await(barrier);
                    boolean registered = inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW);
                    sleep(50); // keep the transaction open so the others contend on the key
                    return registered;
                })));
            }

            long winners = 0;
            for (Future<Boolean> result : results) {
                if (result.get(30, TimeUnit.SECONDS)) {
                    winners++;
                }
            }

            assertThat(winners).isEqualTo(1);
            assertThat(db.count("processed_events")).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void waitingDuplicateRegistersWhenTheFirstTransactionRollsBack() throws Exception {
        var inbox = db.processedEvents();
        var firstRegistered = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> first = executor.submit(() -> db.readCommitted().execute(status -> {
                boolean registered = inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW);
                firstRegistered.countDown();
                sleep(500);
                status.setRollbackOnly();
                return registered;
            }));

            firstRegistered.await(10, TimeUnit.SECONDS);

            long started = System.nanoTime();
            Future<Boolean> second = executor.submit(() -> db.readCommitted().execute(
                    status -> inbox.register(CONSUMER, event, InboxDisposition.ACCEPTED, NOW)));

            assertThat(first.get(10, TimeUnit.SECONDS)).isTrue();
            assertThat(second.get(10, TimeUnit.SECONDS)).isTrue();
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started))
                    .as("the duplicate waited for the first transaction instead of failing")
                    .isGreaterThanOrEqualTo(200);
            assertThat(db.count("processed_events")).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
