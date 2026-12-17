package com.northgate.insurance.platform.internal.adapters.out.hashing;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;

class RequestFingerprintGeneratorTest {

    private static final UUID POLICY_ID = UUID.fromString("6f1c2d3e-4b5a-4c6d-8e7f-90a1b2c3d4e5");

    private final RequestFingerprintGenerator generator = new RequestFingerprintGenerator();

    record Endorsement(BigDecimal insuredValue, LocalDate effectiveDate, String reason) {
    }

    record OptionalField(String reason, Integer validityDays) {
    }

    enum Kind {
        OFFICE
    }

    private String fingerprint(Object payload) {

        return generator.generate(
                IdempotencyOperation.ENDORSE_POLICY,
                Map.of("policyId", POLICY_ID),
                payload).value();
    }

    @Test
    void isDeterministicSha256Hex() {

        var payload = new Endorsement(new BigDecimal("150000.00"), LocalDate.of(2027, 3, 1), "Raise");

        assertThat(fingerprint(payload))
                .matches("^[a-f0-9]{64}$")
                .isEqualTo(fingerprint(payload));
    }

    @Test
    void propertyOrderDoesNotMatter() {

        var first = new LinkedHashMap<String, Object>();
        first.put("a", 1);
        first.put("b", Map.of("y", "1", "x", "2"));

        var second = new LinkedHashMap<String, Object>();
        second.put("b", Map.of("x", "2", "y", "1"));
        second.put("a", 1);

        assertThat(fingerprint(first)).isEqualTo(fingerprint(second));
    }

    @Test
    void numericScaleDoesNotMatterButValueDoes() {

        var date = LocalDate.of(2027, 3, 1);

        assertThat(fingerprint(new Endorsement(new BigDecimal("150000"), date, "r")))
                .isEqualTo(fingerprint(new Endorsement(new BigDecimal("150000.00"), date, "r")))
                .isEqualTo(fingerprint(new Endorsement(new BigDecimal("1.5E+5"), date, "r")))
                .isNotEqualTo(fingerprint(new Endorsement(new BigDecimal("150000.01"), date, "r")));
    }

    @Test
    void differentBusinessValuesProduceDifferentFingerprints() {

        var base = new Endorsement(new BigDecimal("150000"), LocalDate.of(2027, 3, 1), "Raise");

        assertThat(fingerprint(base))
                .isNotEqualTo(fingerprint(new Endorsement(base.insuredValue(), LocalDate.of(2027, 3, 2), "Raise")))
                .isNotEqualTo(fingerprint(new Endorsement(base.insuredValue(), base.effectiveDate(), "Raise ")))
                .isNotEqualTo(fingerprint(new Endorsement(base.insuredValue(), base.effectiveDate(), "raise")));
    }

    @Test
    void resourceIdentifiersAndOperationArePartOfTheFingerprint() {

        var payload = Map.of("reason", "Withdraw");

        var original = generator.generate(
                IdempotencyOperation.CANCEL_POLICY, Map.of("policyId", POLICY_ID), payload).value();

        assertThat(original)
                .isNotEqualTo(generator.generate(
                        IdempotencyOperation.CANCEL_POLICY, Map.of("policyId", UUID.randomUUID()), payload).value())
                .isNotEqualTo(generator.generate(
                        IdempotencyOperation.WITHDRAW_CANCELLATION, Map.of("policyId", POLICY_ID), payload).value());
    }

    @Test
    void absentAndNullOptionalFieldsAreEquivalent() {

        assertThat(fingerprint(new OptionalField("r", null)))
                .isEqualTo(fingerprint(Map.of("reason", "r")))
                .isNotEqualTo(fingerprint(new OptionalField("r", 30)));
    }

    @Test
    void canonicalFormUsesIsoDatesAndEnumNames() {

        var node = tools.jackson.databind.json.JsonMapper.builder().build()
                .valueToTree(Map.of("date", LocalDate.of(2027, 1, 5), "kind", Kind.OFFICE, "n", new BigDecimal("10.50")));

        assertThat(generator.canonicalize(node))
                .isEqualTo("{\"date\":\"2027-01-05\",\"kind\":\"OFFICE\",\"n\":10.5}");
    }
}
