package com.northgate.insurance.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.ServerSocket;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.platform.internal.adapters.out.messaging.RabbitMQIntegrationEventPublisher;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.platform.internal.application.services.messaging.OutboxPublisherService;
import com.northgate.insurance.platform.internal.application.services.messaging.RetryBackoffPolicy;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.IsolatedInfrastructure;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Scenario C (broker outage and recovery) and scenario H (exhausted message,
 * audited manual replay) against PostgreSQL and RabbitMQ containers, using
 * the production outbox repository, publisher service and RabbitMQ adapter.
 * The application's own scheduled publisher is disabled in this context.
 * A dedicated exchange isolates these messages from other contexts.
 */
class OutboxPublicationIntegrationTest extends ApplicationIntegrationTest {

    private static final String EXCHANGE = "it.publication.events";

    private static final String QUEUE = "it.publication.quotes";

    private static CachingConnectionFactory liveConnections;

    private static CachingConnectionFactory deadConnections;

    @Autowired
    private OutboxPublicationRepositoryInterface repository;

    @Autowired
    private IntegrationEventSerializerInterface serializer;

    @Autowired
    private OutboxMetricsInterface metrics;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private Clock clock;

    private ApiClient api;

    private RabbitTemplate liveTemplate;

    @BeforeAll
    static void brokers() throws Exception {
        var broker = IsolatedInfrastructure.rabbitmq();

        liveConnections = new CachingConnectionFactory(broker.getHost(), broker.getAmqpPort());
        liveConnections.setUsername(broker.getAdminUsername());
        liveConnections.setPassword(broker.getAdminPassword());
        liveConnections.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        liveConnections.setPublisherReturns(true);

        int closedPort;
        try (var socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        deadConnections = new CachingConnectionFactory("127.0.0.1", closedPort);
        deadConnections.setConnectionTimeout(500);
        deadConnections.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        deadConnections.setPublisherReturns(true);

        var admin = new RabbitAdmin(liveConnections);
        var exchange = new TopicExchange(EXCHANGE, true, false);
        var queue = new Queue(QUEUE, true);
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(exchange).with("quote.#"));
        admin.purgeQueue(QUEUE, false);
    }

    @AfterAll
    static void closeBrokers() {
        liveConnections.destroy();
        deadConnections.destroy();
    }

    @BeforeEach
    void setUp() {
        api = new ApiClient(mvc, json);
        liveTemplate = template(liveConnections);
    }

    @Test
    void brokerOutageIsRetriedAndRecoveredWithConfirmedPersistentDelivery() throws Exception {

        UUID eventId = createQuoteAndFindItsEvent();

        // Outage: the transport error schedules a retry, the row stays PENDING
        service(publisher(template(deadConnections)), 5).publishPending();

        Map<String, Object> afterOutage = row(eventId);
        assertThat(afterOutage.get("status")).isEqualTo("PENDING");
        assertThat(afterOutage.get("attempts")).isEqualTo(1);
        assertThat((String) afterOutage.get("last_error")).startsWith("TRANSPORT_ERROR");
        assertThat(afterOutage.get("claim_token")).isNull();
        assertThat(afterOutage.get("published_at")).isNull();

        // Recovery: published only after the broker confirms it
        service(publisher(liveTemplate), 5).publishPending();

        Map<String, Object> afterRecovery = row(eventId);
        assertThat(afterRecovery.get("status")).isEqualTo("PUBLISHED");
        assertThat(afterRecovery.get("published_at")).isNotNull();
        assertThat(afterRecovery.get("claim_token")).isNull();

        Message message = receive(eventId);
        var properties = message.getMessageProperties();
        assertThat(properties.getContentType()).isEqualTo("application/json");
        assertThat(properties.getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(properties.getType()).isEqualTo("QuoteCreated");
        assertThat(properties.getReceivedRoutingKey()).isEqualTo("quote.quote.created");
        assertThat(properties.<Object>getHeader("x-schema-version")).isEqualTo(2);
        assertThat(properties.<Object>getHeader("x-aggregate-type")).isEqualTo("QUOTE");
        assertThat(properties.<Object>getHeader("x-version-event-count")).isEqualTo(1);

        JsonNode envelope = json.readTree(message.getBody());
        assertThat(envelope.get("eventId").asString()).isEqualTo(eventId.toString());
        assertThat(envelope.get("versionEventCount").asInt()).isEqualTo(1);
        assertThat(envelope.get("payload").isObject()).isTrue();
    }

    @Test
    void unroutableEventIsReportedAndNeverConsideredDelivered() {

        var event = new IntegrationEvent(UUID.randomUUID(), "QuoteCreated", 2, "QUOTE", UUID.randomUUID(), 1, 1, 1,
                Instant.now(clock), UUID.randomUUID(), UUID.randomUUID(), "unbound.created", "{}");

        var result = publisher(liveTemplate).publish(event);

        assertThat(result.status()).isEqualTo(PublicationStatus.UNROUTABLE);
        assertThat(result.isConfirmed()).isFalse();
        assertThat(result.isRetryable()).isTrue();
    }

    @Test
    void exhaustedMessageIsReplayedOnlyThroughAnAuditedAdministratorRequest() throws Exception {

        UUID eventId = createQuoteAndFindItsEvent();
        String payloadBefore = jdbc.queryForObject(
                "SELECT payload::text FROM write_model.outbox_messages WHERE event_id = ?", String.class, eventId);

        service(publisher(template(deadConnections)), 1).publishPending();
        assertThat(row(eventId).get("status")).isEqualTo("FAILED");

        String admin = api.login(TestUsers.administrator(context)).accessToken();
        String agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();

        // Inspection: metadata and error, never the payload
        JsonNode failed = api.read(api.get(admin, "/api/operations/outbox/failed?limit=200"));
        JsonNode summary = failed.valueStream()
                .filter(node -> node.get("eventId").asString().equals(eventId.toString()))
                .findFirst().orElseThrow();
        assertThat(summary.has("payload")).isFalse();
        assertThat(summary.get("attempts").asInt()).isEqualTo(1);

        assertThat(api.get(agent, "/api/operations/outbox/failed").getStatus()).isEqualTo(403);
        assertThat(api.command(agent, "/api/operations/outbox/" + eventId + "/replay",
                Map.of("reason", "Not allowed"), null).getStatus()).isEqualTo(403);
        assertThat(api.command(admin, "/api/operations/outbox/" + eventId + "/replay",
                Map.of("reason", " "), null).getStatus()).isEqualTo(400);

        var replayed = api.command(admin, "/api/operations/outbox/" + eventId + "/replay",
                Map.of("reason", "Broker restored"), null);
        assertThat(replayed.getStatus()).isEqualTo(200);
        JsonNode result = api.read(replayed);
        assertThat(result.get("previousAttempts").asInt()).isEqualTo(1);
        UUID auditEventId = UUID.fromString(result.get("auditEventId").asString());

        Map<String, Object> audit = jdbc.queryForMap(
                "SELECT action, performed_by, reason, aggregate_id, occurred_at, "
                        + "metadata ->> 'previousAttempts' AS previous_attempts, "
                        + "metadata ->> 'previousError' AS previous_error "
                        + "FROM write_model.audit_events WHERE event_id = ?",
                auditEventId);
        assertThat(audit.get("action")).isEqualTo("OUTBOX_MESSAGE_REPLAYED");
        assertThat(audit.get("performed_by")).isEqualTo(TestUsers.administrator(context).id().value().toString());
        assertThat(audit.get("reason")).isEqualTo("Broker restored");
        assertThat(audit.get("aggregate_id")).isEqualTo(eventId);
        assertThat(audit.get("occurred_at")).isNotNull();
        assertThat(result.get("replayedAt").asString()).isNotBlank();
        assertThat(audit.get("previous_attempts")).isEqualTo("1");
        assertThat((String) audit.get("previous_error")).isNotBlank();
        assertThat(summary.get("replayable").asBoolean()).isTrue();

        Map<String, Object> pending = row(eventId);
        assertThat(pending.get("status")).isEqualTo("PENDING");
        assertThat(pending.get("attempts")).isEqualTo(0);

        var again = api.command(admin, "/api/operations/outbox/" + eventId + "/replay",
                Map.of("reason", "Twice"), null);
        assertThat(again.getStatus()).isEqualTo(409);
        assertThat(api.read(again).get("code").asString()).isEqualTo("OUTBOX_MESSAGE_NOT_FAILED");

        // The immutable content is untouched, and rows can never be deleted
        assertThat(jdbc.queryForObject("SELECT payload::text FROM write_model.outbox_messages WHERE event_id = ?",
                String.class, eventId)).isEqualTo(payloadBefore);
        assertThatThrownBy(() -> jdbc.update("UPDATE write_model.outbox_messages SET payload = '{}'::jsonb "
                + "WHERE event_id = ?", eventId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM write_model.outbox_messages WHERE event_id = ?", eventId))
                .isInstanceOf(DataAccessException.class);

        service(publisher(liveTemplate), 5).publishPending();
        assertThat(row(eventId).get("status")).isEqualTo("PUBLISHED");
        assertThat(receive(eventId)).isNotNull();
    }

    @Test
    void retiredAuditOnlyEventsCanNeverBeReplayedThroughTheGenericEndpoint() throws Exception {

        // A schema-1 user event exactly as V23 leaves it: FAILED with RETIRED_ROUTE
        UUID retired = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO write_model.outbox_messages (event_id, event_type, schema_version, aggregate_type,
                    aggregate_id, aggregate_version, event_sequence, occurred_at, correlation_id, causation_id,
                    routing_key, payload, status, attempts, next_attempt_at, last_error)
                VALUES (?, 'UserCreated', 1, 'USER', ?, 1, 1, now(), ?, ?, 'user.user.created',
                    '{"userId":"retired"}'::jsonb, 'FAILED', 0, NULL,
                    'RETIRED_ROUTE: user.* integration events have no consumer')
                """, retired, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        String admin = api.login(TestUsers.administrator(context)).accessToken();

        JsonNode failed = api.read(api.get(admin, "/api/operations/outbox/failed?limit=200"));
        JsonNode summary = failed.valueStream()
                .filter(node -> node.get("eventId").asString().equals(retired.toString()))
                .findFirst().orElseThrow();
        assertThat(summary.get("replayable").asBoolean()).isFalse();

        var rejected = api.command(admin, "/api/operations/outbox/" + retired + "/replay",
                Map.of("reason", "Attempted replay of a retired event"), null);
        assertThat(rejected.getStatus()).isEqualTo(409);
        assertThat(api.read(rejected).get("code").asString()).isEqualTo("OUTBOX_MESSAGE_NOT_REPLAYABLE");

        // Unchanged and still retained; no replay audit record
        Map<String, Object> row = row(retired);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat((String) row.get("last_error")).startsWith("RETIRED_ROUTE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM write_model.audit_events WHERE aggregate_id = ?",
                Long.class, retired)).isZero();
    }

    private UUID createQuoteAndFindItsEvent() throws Exception {

        String agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();

        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", "Outbox Bakery",
                "businessType", "RETAIL_SHOP",
                "insuredValue", new BigDecimal("50000"),
                "startDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString(),
                "reason", "Publication test"), UUID.randomUUID());
        assertThat(created.getStatus()).isEqualTo(201);

        UUID quoteId = UUID.fromString(api.read(created).get("quoteId").asString());

        return jdbc.queryForObject("SELECT event_id FROM write_model.outbox_messages "
                + "WHERE aggregate_id = ? AND event_type = 'QuoteCreated'", UUID.class, quoteId);
    }

    private Map<String, Object> row(UUID eventId) {
        return jdbc.queryForMap("SELECT status, attempts, last_error, claim_token, published_at "
                + "FROM write_model.outbox_messages WHERE event_id = ?", eventId);
    }

    private Message receive(UUID eventId) {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            Message message = liveTemplate.receive(QUEUE, 500);
            if (message != null && eventId.toString().equals(message.getMessageProperties().getMessageId())) {
                return message;
            }
        }
        throw new AssertionError("Message " + eventId + " not delivered to " + QUEUE);
    }

    private static RabbitTemplate template(CachingConnectionFactory connections) {
        var template = new RabbitTemplate(connections);
        template.setMandatory(true);
        return template;
    }

    private RabbitMQIntegrationEventPublisher publisher(RabbitTemplate template) {
        return new RabbitMQIntegrationEventPublisher(template, serializer, EXCHANGE, Duration.ofSeconds(2));
    }

    private OutboxPublisherService service(RabbitMQIntegrationEventPublisher publisher, int maxAttempts) {
        // Near-zero backoff so a retry is due immediately; 200 covers rows of other tests.
        return new OutboxPublisherService(repository, publisher,
                new RetryBackoffPolicy(Duration.ofMillis(1), Duration.ofMillis(1), () -> 0.0),
                metrics, 200, maxAttempts, Duration.ofSeconds(15), clock);
    }
}
