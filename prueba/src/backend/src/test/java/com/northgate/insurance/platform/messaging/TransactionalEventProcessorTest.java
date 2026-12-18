package com.northgate.insurance.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.platform.internal.events.TransactionalEventProcessor;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;
import com.northgate.insurance.shared.messaging.OutboxRepositoryInterface;

/** Event sequencing and versionEventCount sealing (ADR 0004). */
class TransactionalEventProcessorTest {

    private static final UUID AGGREGATE = UUID.randomUUID();

    private record TestEvent(UUID eventId, UUID aggregateId, long aggregateVersion, Instant occurredAt,
            String eventType) implements DomainEventInterface {

        static TestEvent of(long version, String type) {
            return new TestEvent(UUID.randomUUID(), AGGREGATE, version, Instant.parse("2027-01-01T00:00:00Z"), type);
        }
    }

    private final List<AuditEvent> audits = new ArrayList<>();

    private final List<IntegrationEvent> outbox = new ArrayList<>();

    private final TransactionalEventProcessor processor = new TransactionalEventProcessor(
            new AuditRepositoryInterface() {
                @Override
                public void append(AuditEvent event) {
                    audits.add(event);
                }

                @Override
                public void appendAll(List<AuditEvent> events) {
                    audits.addAll(events);
                }
            },
            new OutboxRepositoryInterface() {
                @Override
                public void append(IntegrationEvent event) {
                    outbox.add(event);
                }

                @Override
                public void appendAll(List<IntegrationEvent> events) {
                    outbox.addAll(events);
                }
            });

    private static AuditEvent audit(DomainEventInterface event) {
        return new AuditEvent(UUID.randomUUID(), "TEST", event.aggregateId(), event.aggregateVersion(),
                event.eventType(), "tester", "reason", event.occurredAt(), Map.of());
    }

    /** Schema 2 mapper that skips "AuditOnly" events. */
    private static final IntegrationEventMapperInterface MAPPER = (event, context) ->
            "AuditOnly".equals(event.eventType())
                    ? Optional.empty()
                    : Optional.of(new IntegrationEvent(UUID.randomUUID(), event.eventType(), 2, "TEST",
                            event.aggregateId(), event.aggregateVersion(), context.eventSequence(), null,
                            event.occurredAt(), context.correlationId(), context.causationId(), "test.event", "{}"));

    @Test
    void sequencesArePerVersionGapFreeAndSealedWithTheCount() {

        processor.process(List.of(
                TestEvent.of(1, "Created"),
                TestEvent.of(2, "AuditOnly"),
                TestEvent.of(2, "Changed"),
                TestEvent.of(2, "MovementsRegistered")),
                new EventProcessingContext(UUID.randomUUID(), UUID.randomUUID()),
                TransactionalEventProcessorTest::audit, MAPPER);

        assertThat(audits).hasSize(4);
        assertThat(outbox).extracting(IntegrationEvent::aggregateVersion, IntegrationEvent::eventSequence,
                IntegrationEvent::versionEventCount)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, 1, 1),
                        org.assertj.core.groups.Tuple.tuple(2L, 1, 2),
                        org.assertj.core.groups.Tuple.tuple(2L, 2, 2));
        assertThat(outbox).allMatch(IntegrationEvent::isSealed);
    }

    @Test
    void mapperOutputMustMatchTheDomainEventPosition() {

        IntegrationEventMapperInterface wrongVersion = (event, context) -> Optional.of(new IntegrationEvent(
                UUID.randomUUID(), event.eventType(), 2, "TEST", event.aggregateId(), event.aggregateVersion() + 1,
                context.eventSequence(), null, event.occurredAt(), context.correlationId(), context.causationId(),
                "test.event", "{}"));

        assertThatThrownBy(() -> processor.process(List.of(TestEvent.of(1, "Created")),
                new EventProcessingContext(UUID.randomUUID(), UUID.randomUUID()),
                TransactionalEventProcessorTest::audit, wrongVersion))
                .isInstanceOf(IllegalStateException.class);
        assertThat(outbox).isEmpty();
    }
}
