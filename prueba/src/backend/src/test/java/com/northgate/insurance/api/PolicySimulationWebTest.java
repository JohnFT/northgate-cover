package com.northgate.insurance.api;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.policy.internal.adapter.in.web.controllers.PolicyCommandController;
import com.northgate.insurance.policy.internal.application.commands.cancel.CancelPolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.endorse.EndorsePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.application.services.PremiumMovementService;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.services.*;
import com.northgate.insurance.policy.internal.domain.valuobjects.*;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.*;
import com.northgate.insurance.rating.internal.domain.services.RatingService;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

class PolicySimulationWebTest {
    @Test
    void previewsBothChangesWithoutACommandKeyOrWrites() throws Exception {
        var clock = Clock.fixed(Instant.parse("2027-03-01T12:00:00Z"), ZoneOffset.UTC);
        var today = LocalDate.now(clock);
        var actor = UserId.generate();
        var eur = Currency.getInstance("EUR");
        var market = new MarketConfiguration(new MarketConfigurationId("TEST_EUR", 1), 1, eur,
                BigDecimal.valueOf(10000), BigDecimal.valueOf(2000000), BigDecimal.valueOf(100),
                BigDecimal.valueOf(500000), new BigDecimal("1.10"), BigDecimal.valueOf(500000),
                Map.of(BusinessType.RESTAURANT, new BigDecimal("3.40")));
        var policy = Policy.issue(PolicyNumber.generate(2027, 1), UUID.randomUUID(),
                new BusinessInformation("Cafe", BusinessType.RESTAURANT),
                InsuredValue.of(BigDecimal.valueOf(100000), eur), new Money(BigDecimal.valueOf(340), eur),
                today, actor, market, "Issue", today, clock.instant());
        var settings = withSettings().mockMaker(MockMakers.PROXY);
        var actors = mock(CurrentActorProviderInterface.class, settings);
        when(actors.requireCurrentActor()).thenReturn(actor);
        var auth = mock(AuthorizationServiceInterface.class, settings);
        var repo = mock(PolicyRepositoryInterface.class, settings);
        when(repo.findById(policy.getId())).thenReturn(Optional.of(policy));
        var ledger = mock(LedgerServiceInterface.class, settings);
        var timeline = new PremiumTimelineService(new ProrationService());
        var movements = new PremiumMovementService(timeline, ledger);
        var reconciliation = new PremiumReconciliationService(timeline, ledger);
        var rating = new RatingService(mock(MarketConfigurationProviderInterface.class, settings));
        var endorse = new EndorsePolicyCommandHandler(auth, repo, rating, movements, reconciliation,
                ledger, null, null, null, clock);
        var cancel = new CancelPolicyCommandHandler(auth, repo, movements, reconciliation,
                ledger, null, null, null, clock);
        var mvc = MockMvcBuilders.standaloneSetup(new PolicyCommandController(
                endorse, cancel, null, null, actors, null, auth, null)).build();
        var path = "/api/policies/" + policy.getId();
        mvc.perform(post(path + "/endorsements/simulation").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"insuredValue":150000,"effectiveDate":"2027-08-31"}
                        """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.remainingDays").value(183))
                .andExpect(jsonPath("$.newAnnualPremium").value(510.0))
                .andExpect(jsonPath("$.financialImpact").value(85.0));
        mvc.perform(post(path + "/cancel/simulation").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"effectiveDate":"2027-09-01"}
                        """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.remainingDays").value(182))
                .andExpect(jsonPath("$.refund").value(169.07));
        verify(auth).requirePermission(actor, Permission.POLICY_ENDORSE);
        verify(auth).requirePermission(actor, Permission.POLICY_CANCEL);
        verify(repo, never()).save(any());
        verify(ledger, never()).register(any());
        verify(ledger, never()).registerAll(any());
    }
}
