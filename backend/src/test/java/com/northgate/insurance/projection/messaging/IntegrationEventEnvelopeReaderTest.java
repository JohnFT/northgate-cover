package com.northgate.insurance.projection.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;

import com.northgate.insurance.platform.internal.adapters.out.messaging.serialization.JsonIntegrationEventSerializer;
import com.northgate.insurance.projection.internal.adapter.in.messaging.IntegrationEventEnvelopeReader;
import com.northgate.insurance.projection.internal.adapter.in.messaging.ProjectionFailureClassifier;
import com.northgate.insurance.projection.internal.application.exceptions.MalformedEnvelopeException;
import com.northgate.insurance.projection.support.IntegrationEventFixtures;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

import tools.jackson.databind.json.JsonMapper;

/** Strict inbound envelope parsing and failure classification. */
class IntegrationEventEnvelopeReaderTest {

    private final IntegrationEventEnvelopeReader reader = new IntegrationEventEnvelopeReader();

    private final JsonIntegrationEventSerializer serializer = new JsonIntegrationEventSerializer(
            JsonMapper.builder().findAndAddModules().build());

    private final IntegrationEvent event = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-009002")
            .issue(Instant.parse("2027-01-10T09:00:00Z"), "100000.00", "340.00").movements();

    @Test
    void readsWhatTheProducerWritesIncludingTheDeclaredCount() {
        IntegrationEvent read = reader.read(serializer.serialize(event));

        assertThat(read.eventId()).isEqualTo(event.eventId());
        assertThat(read.versionEventCount()).isEqualTo(2);
        assertThat(read.schemaVersion()).isEqualTo(2);
        assertThat(read.routingKey()).isEqualTo(event.routingKey());
    }

    @Test
    void readsLegacySchemaOneEnvelopesWithoutACount() {
        IntegrationEvent legacy = IntegrationEventFixtures.asLegacySchema1(event);
        IntegrationEvent read = reader.read(serializer.serialize(legacy));
        assertThat(read.schemaVersion()).isEqualTo(1);
        assertThat(read.versionEventCount()).isNull();
    }

    @Test
    void rejectsMalformedUnsupportedOrIncompleteEnvelopes() {
        String valid = new String(serializer.serialize(event), StandardCharsets.UTF_8);

        assertMalformed("{\"eventId\": not json");
        assertMalformed(valid + " trailing");
        assertMalformed(valid.replace("\"schemaVersion\":2", "\"schemaVersion\":3"));
        assertMalformed(valid.replace("\"versionEventCount\":2,", ""));
        assertMalformed("[]");
        assertMalformed("x".repeat(300 * 1024));
    }

    @Test
    void transientDatabaseFailuresAreRetriedAndContractViolationsAreNot() {
        assertThat(ProjectionFailureClassifier.isTransient(new QueryTimeoutException("timeout"))).isTrue();
        assertThat(ProjectionFailureClassifier.isTransient(new UncategorizedSQLException("lock", "SELECT",
                new SQLException("lock timeout", "55P03")))).isTrue();
        assertThat(ProjectionFailureClassifier.isTransient(new UncategorizedSQLException("deadlock", "UPDATE",
                new SQLException("deadlock", "40P01")))).isTrue();
        assertThat(ProjectionFailureClassifier.isTransient(new DataIntegrityViolationException("dup"))).isFalse();
        assertThat(ProjectionFailureClassifier.isTransient(new MalformedEnvelopeException("bad"))).isFalse();
        assertThat(ProjectionFailureClassifier.isTransient(new IllegalStateException("bug"))).isFalse();
    }

    private void assertMalformed(String body) {
        assertThatThrownBy(() -> reader.read(body.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(MalformedEnvelopeException.class);
    }
}
