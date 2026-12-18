package com.northgate.insurance.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.services.MarketAdministrationService;
import com.northgate.insurance.rating.internal.application.services.MarketAdministrationService.NewVersion;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/**
 * Markets live in the database: versions plus the periods in which they are in force.
 * Uses its own currency (GBP) so the EUR/USD/COP markets of other tests never change.
 */
class MarketAdministrationIntegrationTest extends ApplicationIntegrationTest {

    static final Currency GBP = Currency.getInstance("GBP");

    @Autowired
    MarketAdministrationService markets;

    @Autowired
    MarketConfigurationProviderInterface provider;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    ApplicationContext context;

    @Test
    void theInitialVersionsAreInForceWithTheDefaultCurrencyFirst() {
        assertThat(provider.availableConfigurations()).extracting(m -> m.currency().getCurrencyCode())
                .startsWith("EUR").contains("USD", "COP");
        var eur = provider.getConfiguration(Currency.getInstance("EUR"));
        assertThat(eur.id()).isEqualTo(new MarketConfigurationId("EXERCISE_EUR", 1));
        assertThat(eur.rateFor(BusinessType.RESTAURANT)).isEqualByComparingTo("3.40");
    }

    @Test
    void versionsArePutInForceReplacedEndedAndCancelled() {
        var admin = TestUsers.administrator(context).id().value();
        var v1 = markets.createVersion(gbp(new BigDecimal("150")), admin);
        assertThat(v1.version()).isEqualTo(1);
        assertThatThrownBy(() -> provider.getConfiguration(GBP)).isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCode.UNSUPPORTED_CURRENCY);

        var first = markets.schedule(v1.id(), null, null, false, admin);
        assertThat(provider.getConfiguration(GBP).id()).isEqualTo(v1.id());

        var v2 = markets.createVersion(gbp(new BigDecimal("175")), admin);
        assertThat(v2.version()).isEqualTo(2);
        var tomorrow = Instant.now().plus(Duration.ofDays(1));
        assertThatThrownBy(() -> markets.schedule(v2.id(), tomorrow, null, false, admin))
                .extracting("code").isEqualTo(ErrorCode.MARKET_ACTIVATION_OVERLAP);

        var second = markets.schedule(v2.id(), tomorrow, null, true, admin);
        assertThat(provider.getConfiguration(GBP).id()).as("v2 starts tomorrow").isEqualTo(v1.id());
        assertThat(jdbc.queryForObject("SELECT valid_to FROM write_model.market_activations WHERE id = ?",
                java.sql.Timestamp.class, first.id()).toInstant()).isEqualTo(second.validFrom());

        markets.cancel(second.id());
        assertThatThrownBy(() -> markets.cancel(first.id()))
                .extracting("code").isEqualTo(ErrorCode.MARKET_ACTIVATION_NOT_CHANGEABLE);

        markets.end(first.id(), null, admin);
        assertThatThrownBy(() -> provider.getConfiguration(GBP))
                .extracting("code").isEqualTo(ErrorCode.UNSUPPORTED_CURRENCY);
        assertThat(provider.availableConfigurations()).noneMatch(m -> m.currency().equals(GBP));
        assertThatThrownBy(() -> markets.end(first.id(), null, admin))
                .extracting("code").isEqualTo(ErrorCode.MARKET_ACTIVATION_NOT_CHANGEABLE);
    }

    @Test
    void rejectsInvalidVersionsAndPeriods() {
        var admin = TestUsers.administrator(context).id().value();
        assertThatThrownBy(() -> markets.createVersion(new NewVersion("EXERCISE_EUR", "USD", BigDecimal.ONE,
                BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, rates()), admin))
                .as("a market keeps its currency")
                .extracting("code").isEqualTo(ErrorCode.INVALID_MARKET_CONFIGURATION);
        assertThatThrownBy(() -> markets.createVersion(new NewVersion("TEST_GBP_BAD", "GBP", BigDecimal.TEN,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, rates()), admin))
                .extracting("code").isEqualTo(ErrorCode.INVALID_MARKET_CONFIGURATION);
        assertThatThrownBy(() -> markets.schedule(new MarketConfigurationId("EXERCISE_EUR", 1),
                Instant.now().minus(Duration.ofDays(1)), null, true, admin))
                .extracting("code").isEqualTo(ErrorCode.INVALID_MARKET_ACTIVATION);
        assertThatThrownBy(() -> markets.schedule(new MarketConfigurationId("EXERCISE_EUR", 99), null, null,
                false, admin)).extracting("code").isEqualTo(ErrorCode.MARKET_VERSION_NOT_FOUND);
    }

    @Test
    void theDatabaseNeverRewritesThePastNorOverlapsPeriods() {
        var eur = jdbc.queryForObject("SELECT id FROM write_model.market_activations WHERE market_id = 'EXERCISE_EUR'",
                UUID.class);
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE write_model.market_activations SET valid_from = now() WHERE id = ?", eur))
                .hasMessageContaining("Only the end of a market activation can change");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM write_model.market_activations WHERE id = ?", eur))
                .hasMessageContaining("cannot be deleted");
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO write_model.market_activations (id, market_id, version, currency, valid_from, created_at)
                VALUES (gen_random_uuid(), 'EXERCISE_EUR', 1, 'EUR', now() + interval '1 day', now())
                """)).hasMessageContaining("overlap");
    }

    @Test
    void onlyAdministratorsManageMarkets() throws Exception {
        var api = new ApiClient(mvc, json);
        var admin = api.login(TestUsers.administrator(context)).accessToken();
        var overview = api.read(api.get(admin, "/api/v1/markets"));
        assertThat(overview.get("versions").size()).isGreaterThanOrEqualTo(3);
        assertThat(overview.get("periods").findValuesAsString("status")).contains("ACTIVE");

        var agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();
        assertThat(api.get(agent, "/api/markets").getStatus()).isEqualTo(403);
        var created = api.command(agent, "/api/markets/versions", Map.of("marketId", "X"), null);
        assertThat(created.getStatus()).isIn(400, 403);
        var cancel = mvc.perform(MockMvcRequestBuilders.delete("/api/markets/periods/" + UUID.randomUUID())
                .header("Authorization", "Bearer " + agent)).andReturn().getResponse();
        assertThat(cancel.getStatus()).isEqualTo(403);

        var overlap = api.command(admin, "/api/markets/periods",
                Map.of("marketId", "EXERCISE_EUR", "version", 1), null);
        assertThat(overlap.getStatus()).isEqualTo(409);
        assertThat(api.read(overlap).get("code").asString()).isEqualTo("MARKET_ACTIVATION_OVERLAP");
    }

    private static NewVersion gbp(BigDecimal minimumPremium) {
        return new NewVersion("TEST_GBP", "GBP", new BigDecimal("9000"), new BigDecimal("1800000"), minimumPremium,
                new BigDecimal("450000"), new BigDecimal("1.10"), new BigDecimal("450000"), rates());
    }

    private static Map<BusinessType, BigDecimal> rates() {
        return Map.of(BusinessType.OFFICE, new BigDecimal("1.20"), BusinessType.RETAIL_SHOP, new BigDecimal("2.10"),
                BusinessType.RESTAURANT, new BigDecimal("3.40"), BusinessType.WORKSHOP, new BigDecimal("4.50"));
    }
}
