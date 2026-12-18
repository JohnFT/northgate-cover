package com.northgate.insurance.quotation.internal.adapter.in.web.controllers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.service.QuoteReviewService;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Quotations")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/quotes")
public class QuoteSimulationController {
    // PolicyTerm specifies one year and is internal to the policy module.
    private static final int COVERAGE_MONTHS = 12;
    private final QuoteReviewService review = new QuoteReviewService();
    private final CurrentActorProviderInterface actors;
    private final AuthorizationServiceInterface authorization;
    private final MarketConfigurationProviderInterface markets;
    private final RatingServiceInterface rating;

    public QuoteSimulationController(CurrentActorProviderInterface actors, AuthorizationServiceInterface authorization,
            MarketConfigurationProviderInterface markets, RatingServiceInterface rating) {
        this.actors = actors;
        this.authorization = authorization;
        this.markets = markets;
        this.rating = rating;
    }

    public record QuoteSimulationRequest(String currency, @NotNull BusinessType businessType,
            @NotNull @Size(min = 1, max = 20) List<@NotNull @Positive BigDecimal> insuredValues) {}

    public record QuoteSimulationOption(BigDecimal insuredValue, BigDecimal basePremium, BigDecimal riskLoading,
            BigDecimal minimumPremiumAdjustment, BigDecimal annualPremium, boolean riskLoadingApplied,
            boolean manualReviewRequired) {}

    public record QuoteSimulation(String marketId, int marketVersion, String currency,
            BigDecimal minimumInsuredValue, BigDecimal maximumInsuredValue, BigDecimal minimumPremium,
            BigDecimal riskLoadingThreshold, BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold,
            int startDateWindowDays, int coverageMonths, List<QuoteSimulationOption> options) {}

    public record Markets(String defaultCurrency, List<Market> markets) {}

    public record Market(String currency, String marketId, int marketVersion,
            BigDecimal minimumInsuredValue, BigDecimal maximumInsuredValue, BigDecimal minimumPremium,
            BigDecimal riskLoadingThreshold, BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold,
            Map<BusinessType, BigDecimal> rates, int startDateWindowDays, int coverageMonths) {}

    @GetMapping("/markets")
    @Operation(summary = "List active quote markets", description = "Requires QUOTE_CREATE.")
    @ApiResponse(responseCode = "200", description = "Active markets", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public Markets markets() {
        authorization.requirePermission(actors.requireCurrentActor(), Permission.QUOTE_CREATE);
        return new Markets(markets.getConfiguration().currency().getCurrencyCode(),
                markets.availableConfigurations().stream().map(m -> new Market(
                        m.currency().getCurrencyCode(), m.id().marketId(), m.version(),
                        m.minimumInsuredValue(), m.maximumInsuredValue(), m.minimumPremium(),
                        m.riskLoadingThreshold(), m.riskLoadingFactor(), m.manualReviewThreshold(),
                        m.rates(), Quote.START_DATE_WINDOW_DAYS, COVERAGE_MONTHS)).toList());
    }

    @Operation(summary = "Simulate quote premiums", description = "Requires QUOTE_CREATE. No quote is created.")
    @ApiResponse(responseCode = "200", description = "Options in request order", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @PostMapping("/simulations")
    public QuoteSimulation simulate(@Valid @RequestBody QuoteSimulationRequest request) {
        authorization.requirePermission(actors.requireCurrentActor(), Permission.QUOTE_CREATE);
        var market = markets.forCurrency(request.currency());
        var options = request.insuredValues().stream().map(amount -> {
            market.validateInsuredValue(amount);
            var value = InsuredValue.of(amount, market.currency());
            var price = rating.calculatePremiumBreakdown(request.businessType(), value, market);
            return new QuoteSimulationOption(value.amount(), price.basePremium(), price.riskLoading(),
                    price.minimumPremiumAdjustment(), price.annualPremium().amount(), price.riskLoadingApplied(),
                    review.evaluate(value, market) == ReviewStatus.PENDING);
        }).toList();
        return new QuoteSimulation(market.id().marketId(), market.version(), market.currency().getCurrencyCode(),
                market.minimumInsuredValue(), market.maximumInsuredValue(), market.minimumPremium(),
                market.riskLoadingThreshold(), market.riskLoadingFactor(), market.manualReviewThreshold(),
                Quote.START_DATE_WINDOW_DAYS, COVERAGE_MONTHS, options);
    }
}
