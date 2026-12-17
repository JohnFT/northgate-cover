package com.northgate.insurance.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.QuoteStream;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.shared.messaging.IntegrationEvent;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.Eventually;
import com.northgate.insurance.support.IsolatedInfrastructure;
import com.northgate.insurance.support.MessagingIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Scenarios D (duplicate and out-of-order delivery) and G (schema evolution)
 * through RabbitMQ and the real projection listener. Messages are published
 * directly to the events exchange, exactly as the outbox publisher would.
 */
class ProjectionDeliveryEndToEndTest extends MessagingIntegrationTest {

    private static final String EXCHANGE = "northgate.events";

    private static final String QUOTE_DLQ = "northgate.quote.projection.dlq";

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private IntegrationEventSerializerInterface serializer;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private Clock clock;

    private ApiClient api;

    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiClient(mvc, json);
        admin = api.login(TestUsers.administrator(context)).accessToken();
    }

    @Test
    void outOfOrderAndDuplicateDeliveriesConvergeToTheSameReadModel() throws Exception {

        Instant now = clock.instant();
        var quote = new QuoteStream();
        IntegrationEvent created = quote.created(now, now.plus(Duration.ofDays(30)), ReviewStatus.PENDING,
                "Out Of Order Diner");
        IntegrationEvent approved = quote.approved(2, now.plusSeconds(60));
        IntegrationEvent issued = quote.issued(3, now.plusSeconds(120), UUID.randomUUID());

        // Newest first, then every event delivered twice
        deliver(issued);
        deliver(approved);
        deliver(created);
        deliver(created);
        deliver(issued);
        deliver(approved);

        JsonNode view = awaitVersion(quote.quoteId(), 3);
        assertThat(view.get("status").asString()).isEqualTo("ISSUED");
        assertThat(view.get("reviewStatus").asString()).isEqualTo("APPROVED");

        JsonNode checkpoints = api.read(api.get(admin, "/api/operations/projections/checkpoints/" + quote.quoteId()));
        assertThat(checkpoints).hasSize(1);
        assertThat(checkpoints.get(0).get("lastAppliedVersion").asLong()).isEqualTo(3);
        assertThat(checkpoints.get(0).get("lastAppliedEventId").asString()).isEqualTo(issued.eventId().toString());

        assertThat(api.read(api.get(admin, "/api/operations/projections/stalled")).valueStream()
                .noneMatch(node -> node.get("aggregateId").asString().equals(quote.quoteId().toString())))
                .isTrue();
    }

    @Test
    void legacySchemaOneEventsAreStillProjected() throws Exception {

        Instant now = clock.instant();
        var quote = new QuoteStream();
        // Schema 1: aggregate type "Quote" and the historical "QuoteCreated" type on rejections
        IntegrationEvent created = IntegrationEventFixtures.asLegacySchema1(
                quote.created(now, now.plus(Duration.ofDays(30)), ReviewStatus.PENDING, "Legacy Workshop"));
        IntegrationEvent rejected = IntegrationEventFixtures.asLegacySchema1(quote.rejected(2, now.plusSeconds(30)));

        assertThat(created.schemaVersion()).isEqualTo(1);
        assertThat(rejected.eventType()).isEqualTo("QuoteCreated");

        deliver(rejected);
        deliver(created);

        JsonNode view = awaitVersion(quote.quoteId(), 2);
        assertThat(view.get("reviewStatus").asString()).isEqualTo("REJECTED");
    }

    @Test
    void unsupportedSchemaAndMalformedMessagesAreDeadLetteredNotDropped() throws Exception {

        Instant now = clock.instant();
        var quote = new QuoteStream();
        IntegrationEvent current = quote.created(now, now.plus(Duration.ofDays(30)), ReviewStatus.NOT_REQUIRED,
                "Future Schema Shop");
        IntegrationEvent future = new IntegrationEvent(current.eventId(), current.eventType(), 3,
                current.aggregateType(), current.aggregateId(), current.aggregateVersion(), current.eventSequence(),
                current.versionEventCount(), current.occurredAt(), current.correlationId(), current.causationId(),
                current.routingKey(), current.payload());

        deliver(future);

        String malformedId = UUID.randomUUID().toString();
        var properties = new MessageProperties();
        properties.setMessageId(malformedId);
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        rabbitTemplate.send(EXCHANGE, "quote.quote.created",
                new Message("{\"eventId\": not json".getBytes(StandardCharsets.UTF_8), properties));

        assertThat(awaitDeadLetter(future.eventId().toString())).isNotNull();
        assertThat(awaitDeadLetter(malformedId)).isNotNull();

        assertThat(api.get(admin, "/api/quotes/" + quote.quoteId()).getStatus()).isEqualTo(404);
    }

    /**
     * Executes runbook 2 ("Messages in a DLQ") literally against the broker
     * container: enable the shovel plugin, declare a self-deleting dynamic
     * shovel from the DLQ to the projection queue, and observe the read model
     * catch up. The message is placed in the DLQ directly, exactly as the
     * listener leaves it after exhausting its transient retries.
     */
    @Test
    void deadLetteredMessagesAreRecoveredWithTheDocumentedShovelProcedure() throws Exception {

        Instant now = clock.instant();
        var quote = new QuoteStream();
        IntegrationEvent created = quote.created(now, now.plus(Duration.ofDays(30)), ReviewStatus.NOT_REQUIRED,
                "Recovered Bakery");

        var properties = new MessageProperties();
        properties.setMessageId(created.eventId().toString());
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        rabbitTemplate.send("", QUOTE_DLQ, new Message(serializer.serialize(created), properties));

        assertThat(api.get(admin, "/api/quotes/" + quote.quoteId()).getStatus()).isEqualTo(404);

        var broker = IsolatedInfrastructure.rabbitmq();
        assertSucceeded(broker.execInContainer(
                "rabbitmq-plugins", "enable", "rabbitmq_shovel", "rabbitmq_shovel_management"));
        assertSucceeded(broker.execInContainer(
                "rabbitmqctl", "set_parameter", "-p", "/", "shovel", "quote-dlq-recovery", """
                {"src-protocol": "amqp091", "src-uri": "amqp:///%2F",
                 "src-queue": "northgate.quote.projection.dlq",
                 "dest-protocol": "amqp091", "dest-uri": "amqp:///%2F",
                 "dest-queue": "northgate.quote.projection",
                 "ack-mode": "on-confirm", "src-delete-after": "queue-length"}"""));

        JsonNode view = awaitVersion(quote.quoteId(), 1);
        assertThat(view.get("businessName").asString()).isEqualTo("Recovered Bakery");

        // The shovel removes itself once the messages present at start were moved
        Eventually.await("shovel removed", TIMEOUT, () -> {
            var parameters = broker.execInContainer("rabbitmqctl", "list_parameters", "-p", "/");
            return parameters.getStdout().contains("quote-dlq-recovery") ? null : Boolean.TRUE;
        });
    }

    private static void assertSucceeded(org.testcontainers.containers.Container.ExecResult result) {
        assertThat(result.getExitCode())
                .as("%s%n%s", result.getStdout(), result.getStderr())
                .isZero();
    }

    private void deliver(IntegrationEvent event) {
        var properties = new MessageProperties();
        properties.setMessageId(event.eventId().toString());
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        rabbitTemplate.send(EXCHANGE, event.routingKey(), new Message(serializer.serialize(event), properties));
    }

    private JsonNode awaitVersion(UUID quoteId, long version) throws Exception {
        return Eventually.await("quote " + quoteId + " v" + version, TIMEOUT, () -> {
            var response = api.get(admin, "/api/quotes/" + quoteId);
            if (response.getStatus() != 200) {
                return null;
            }
            JsonNode body = api.read(response);
            return body.get("projectedAggregateVersion").asLong() == version ? body : null;
        });
    }

    /** Every dead letter drained so far, by message id: draining never loses a message. */
    private final java.util.Map<String, Message> deadLetters = new java.util.concurrent.ConcurrentHashMap<>();

    private Message awaitDeadLetter(String messageId) throws Exception {
        return Eventually.await("dead letter " + messageId, TIMEOUT, () -> {
            Message message;
            while ((message = rabbitTemplate.receive(QUOTE_DLQ, 100)) != null) {
                String id = message.getMessageProperties().getMessageId();
                if (id != null) {
                    deadLetters.put(id, message);
                }
            }
            return deadLetters.get(messageId);
        });
    }
}
