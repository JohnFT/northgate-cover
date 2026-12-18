package com.northgate.insurance.policy.internal.domain.aggregates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.northgate.insurance.policy.internal.domain.models.PolicyStatus;
import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

@DisplayName("Policy business errors")
class PolicyTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");

    private static final UserId ACTOR = UserId.generate();

    private static final MarketConfiguration MARKET = new MarketConfiguration(
            new MarketConfigurationId("TEST_EUR", 1),
            1,
            EUR,
            new BigDecimal("10000"),
            new BigDecimal("1000000"),
            new BigDecimal("100"),
            new BigDecimal("500000"),
            new BigDecimal("1.2"),
            new BigDecimal("750000"),
            Map.of(BusinessType.OFFICE, new BigDecimal("2.5")));

    private Policy policy;

    @BeforeEach
    void issuePolicy() {
        policy = issue(TODAY);
    }

    @Test
    void policyStartingTodayIsActive() {
        assertEquals(PolicyStatus.ACTIVE, policy.getStatus(TODAY));
    }

    @Test
    void policyStartingTomorrowIsPendingAndCannotBeEndorsed() {
        var pending = issue(TODAY.plusDays(1));

        assertEquals(PolicyStatus.PENDING, pending.getStatus(TODAY));
        assertCode(ErrorCode.POLICY_NOT_ACTIVE,
                () -> endorse(pending, "200000", TODAY.plusDays(2), TODAY));
    }

    @Test
    void rejectsIssuanceWithPastStartDate() {
        assertCode(ErrorCode.POLICY_START_DATE_IN_PAST,
                () -> issue(TODAY.minusDays(1)));
    }

    @Nested
    class Endorsement {

        @Test
        void rejectsPastEffectiveDate() {
            assertCode(ErrorCode.INVALID_EFFECTIVE_DATE,
                    () -> endorse(policy, "200000", TODAY.minusDays(1), TODAY.plusDays(1)));
        }

        @Test
        void rejectsEffectiveDateOutsideTerm() {
            assertCode(ErrorCode.INVALID_EFFECTIVE_DATE,
                    () -> endorse(policy, "200000", TODAY.plusYears(1), TODAY));
        }

        @Test
        void rejectsUnchangedInsuredValue() {
            assertCode(ErrorCode.INSURED_VALUE_UNCHANGED,
                    () -> endorse(policy, "100000", TODAY.plusDays(10), TODAY));
        }

        @Test
        void rejectsInsuredValueOutsideMarketLimits() {
            var exception = assertCode(ErrorCode.INVALID_INSURED_VALUE,
                    () -> endorse(policy, "2000000", TODAY.plusDays(10), TODAY));

            assertEquals(EUR.getCurrencyCode(), exception.getMetadata().get("currency"));
        }

        @Test
        void allowsOnlyOnePendingEndorsement() {
            endorse(policy, "300000", TODAY.plusDays(60), TODAY);

            // Later, earlier and same-day dates are all rejected while version 2 is pending.
            for (int day : new int[] {90, 30, 60}) {
                var exception = assertCode(ErrorCode.ENDORSEMENT_ALREADY_SCHEDULED,
                        () -> endorse(policy, "200000", TODAY.plusDays(day), TODAY));
                assertEquals(TODAY.plusDays(60).toString(), exception.getMetadata().get("effectiveDate"));
                assertEquals(2L, exception.getMetadata().get("versionNumber"));
            }
            assertEquals(2, policy.getVersions().size());

            // Once it is in force, the next endorsement is accepted again.
            endorse(policy, "200000", TODAY.plusDays(70), TODAY.plusDays(60));
            assertEquals(3, policy.getVersions().size());
        }

        @Test
        void endorsementEffectiveTodayIsNotPending() {
            endorse(policy, "300000", TODAY, TODAY);
            endorse(policy, "200000", TODAY.plusDays(10), TODAY);

            assertEquals(3, policy.getVersions().size());
        }

        @Test
        void withdrawnEndorsementNeverTakesEffect() {
            endorse(policy, "300000", TODAY.plusDays(60), TODAY);

            var withdrawn = policy.withdrawEndorsement(2, ACTOR, "Entered by mistake", TODAY, instantOf(TODAY));

            assertEquals("Entered by mistake", withdrawn.withdrawalReason());
            assertEquals(3, policy.getVersion());
            assertEquals(1, policy.getVersionAt(TODAY.plusDays(90)).orElseThrow().versionNumber());
            assertEquals(0, new BigDecimal("100000").compareTo(
                    policy.getInsuredValue(TODAY.plusDays(90)).orElseThrow().amount()));

            // No longer pending: a new endorsement is allowed, rated against version 1, numbered 3.
            var next = endorse(policy, "100001", TODAY.plusDays(60), TODAY);
            assertEquals(3, next.versionNumber());
        }

        @Test
        void onlyTheLatestPendingEndorsementCanBeWithdrawn() {
            assertCode(ErrorCode.ENDORSEMENT_NOT_PENDING,
                    () -> policy.withdrawEndorsement(1, ACTOR, "Mistake", TODAY, instantOf(TODAY)));

            endorse(policy, "300000", TODAY.plusDays(10), TODAY);
            assertCode(ErrorCode.ENDORSEMENT_NOT_PENDING,
                    () -> policy.withdrawEndorsement(1, ACTOR, "Mistake", TODAY, instantOf(TODAY)));

            // Already in force on day 10.
            assertCode(ErrorCode.ENDORSEMENT_NOT_PENDING,
                    () -> policy.withdrawEndorsement(2, ACTOR, "Mistake", TODAY.plusDays(10), instantOf(TODAY.plusDays(10))));

            policy.withdrawEndorsement(2, ACTOR, "Mistake", TODAY, instantOf(TODAY));
            assertCode(ErrorCode.ENDORSEMENT_NOT_PENDING,
                    () -> policy.withdrawEndorsement(2, ACTOR, "Again", TODAY, instantOf(TODAY)));
        }

        @Test
        void scheduledCancellationTakesPrecedenceOverStatus() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertCode(ErrorCode.CANCELLATION_ALREADY_SCHEDULED,
                    () -> endorse(policy, "200000", TODAY.plusDays(10), TODAY));
        }

        @Test
        void effectiveCancellationTakesPrecedenceOverStatus() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertCode(ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    () -> endorse(policy, "200000", TODAY.plusDays(40), TODAY.plusDays(31)));
        }

        @Test
        void expiredPolicyIsNotActive() {
            var afterExpiry = policy.getPolicyTerm().endDate().plusDays(1);

            assertCode(ErrorCode.POLICY_NOT_ACTIVE,
                    () -> endorse(policy, "200000", afterExpiry, afterExpiry));
        }
    }

    @Nested
    class Cancellation {

        @Test
        void rejectsPastEffectiveDate() {
            assertCode(ErrorCode.INVALID_EFFECTIVE_DATE,
                    () -> cancel(policy, TODAY.minusDays(1), TODAY.plusDays(1)));
        }

        @Test
        void rejectsEffectiveDateOutsideTerm() {
            assertCode(ErrorCode.INVALID_EFFECTIVE_DATE,
                    () -> cancel(policy, TODAY.plusYears(1), TODAY));
        }

        @Test
        void allowsOnlyOneOutstandingCancellation() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertEquals(PolicyStatus.CANCELLATION_SCHEDULED, policy.getStatus(TODAY));
            assertCode(ErrorCode.CANCELLATION_ALREADY_SCHEDULED,
                    () -> cancel(policy, TODAY.plusDays(20), TODAY));
        }

        @Test
        void cancelledPolicyCannotBeCancelledAgain() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertCode(ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    () -> cancel(policy, TODAY.plusDays(40), TODAY.plusDays(30)));
        }
    }

    @Nested
    class Withdrawal {

        @Test
        void requiresAScheduledCancellation() {
            assertCode(ErrorCode.CANCELLATION_NOT_SCHEDULED,
                    () -> withdraw(policy, TODAY));
        }

        @Test
        void allowedStrictlyBeforeEffectiveDate() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            var withdrawn = withdraw(policy, TODAY.plusDays(29));

            assertTrue(withdrawn.isWithdrawn());
            assertEquals(PolicyStatus.ACTIVE, policy.getStatus(TODAY.plusDays(29)));
            assertEquals(3, policy.getVersion());
        }

        @Test
        void rejectedOnEffectiveDate() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertCode(ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    () -> withdraw(policy, TODAY.plusDays(30)));
        }

        @Test
        void rejectedAfterEffectiveDate() {
            cancel(policy, TODAY.plusDays(30), TODAY);

            assertCode(ErrorCode.CANCELLATION_ALREADY_EFFECTIVE,
                    () -> withdraw(policy, TODAY.plusDays(31)));
        }

        @Test
        void withdrawnCancellationCannotBeWithdrawnAgain() {
            cancel(policy, TODAY.plusDays(30), TODAY);
            withdraw(policy, TODAY.plusDays(1));

            assertCode(ErrorCode.CANCELLATION_NOT_SCHEDULED,
                    () -> withdraw(policy, TODAY.plusDays(2)));
        }
    }

    @Test
    void previewUsesCommandTimelineWithoutChangingPolicy() {
        policy.pullDomainEvents();
        var date = TODAY.plusDays(30);
        var preview = policy.previewEndorsement(insured("200000"), new Money(new BigDecimal("500"), EUR),
                date, ACTOR, TODAY, NOW);
        assertEquals(1, policy.getVersion());
        assertEquals(0, preview.pullDomainEvents().size());
        assertEquals(0, policy.pullDomainEvents().size());
        endorse(policy, "200000", date, TODAY);
        var timeline = new com.northgate.insurance.policy.internal.domain.services.PremiumTimelineService(
                new com.northgate.insurance.policy.internal.domain.services.ProrationService());
        assertEquals(timeline.calculateExpectedEndorsements(policy), timeline.calculateExpectedEndorsements(preview));
    }

    private static Policy issue(LocalDate startDate) {
        return Policy.issue(
                PolicyNumber.generate(2026, 1),
                UUID.randomUUID(),
                new BusinessInformation("Northgate Test Office", BusinessType.OFFICE),
                insured("100000"),
                new Money(new BigDecimal("250"), EUR),
                startDate,
                ACTOR,
                MARKET,
                "Issuance",
                TODAY,
                NOW);
    }

    private static com.northgate.insurance.policy.internal.domain.entities.PolicyVersion endorse(
            Policy policy,
            String insuredValue,
            LocalDate effectiveDate,
            LocalDate today) {

        return policy.endorse(
                insured(insuredValue),
                new Money(new BigDecimal("500"), EUR),
                effectiveDate,
                ACTOR,
                "Endorsement",
                today,
                instantOf(today));
    }

    private static void cancel(
            Policy policy,
            LocalDate effectiveDate,
            LocalDate today) {

        policy.cancel(
                effectiveDate,
                ACTOR,
                "Cancellation",
                today,
                instantOf(today));
    }

    private static com.northgate.insurance.policy.internal.domain.entities.CancellationRequest withdraw(
            Policy policy,
            LocalDate today) {

        return policy.withdrawCancellation(
                ACTOR,
                "Withdrawal",
                today,
                instantOf(today));
    }

    private static InsuredValue insured(String amount) {
        return InsuredValue.of(new BigDecimal(amount), EUR);
    }

    private static Instant instantOf(LocalDate date) {
        return NOW.plusSeconds(86_400L * (date.toEpochDay() - TODAY.toEpochDay()) + 1);
    }

    private static BusinessException assertCode(
            ErrorCode expected,
            Executable executable) {

        var exception = assertThrows(BusinessException.class, executable);

        assertEquals(expected, exception.getCode());

        return exception;
    }
}
