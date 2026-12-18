package com.northgate.insurance.rating.internal.adapter.in.web.controllers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.rating.internal.application.ports.MarketConfigurationRepositoryInterface.StoredMarketConfiguration;
import com.northgate.insurance.rating.internal.application.services.MarketAdministrationService;
import com.northgate.insurance.rating.internal.application.services.MarketAdministrationService.NewVersion;
import com.northgate.insurance.rating.internal.domain.models.MarketActivation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Market configurations: immutable versions and the periods in which they are in force. */
@Tag(name = "Markets")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/markets")
public class MarketAdministrationController {

    private final CurrentActorProviderInterface actors;
    private final AuthorizationServiceInterface authorization;
    private final MarketAdministrationService markets;

    public MarketAdministrationController(CurrentActorProviderInterface actors,
            AuthorizationServiceInterface authorization, MarketAdministrationService markets) {
        this.actors = actors;
        this.authorization = authorization;
        this.markets = markets;
    }

    public record MarketsOverview(Instant now, List<MarketVersion> versions, List<MarketPeriod> periods) {}

    public record MarketVersion(String marketId, int version, String currency, BigDecimal minimumInsuredValue,
            BigDecimal maximumInsuredValue, BigDecimal minimumPremium, BigDecimal riskLoadingThreshold,
            BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold, Map<BusinessType, BigDecimal> rates,
            Instant createdAt, UUID createdBy) {}

    public record MarketPeriod(UUID activationId, String marketId, int version, String currency, Instant validFrom,
            Instant validTo, MarketActivation.Status status, Instant createdAt, UUID createdBy, Instant endedAt,
            UUID endedBy) {}

    public record CreateMarketVersionRequest(@NotBlank String marketId, @NotBlank String currency,
            @NotNull @Positive BigDecimal minimumInsuredValue, @NotNull @Positive BigDecimal maximumInsuredValue,
            @NotNull @Positive BigDecimal minimumPremium, @NotNull @Positive BigDecimal riskLoadingThreshold,
            @NotNull @Positive BigDecimal riskLoadingFactor, @NotNull @Positive BigDecimal manualReviewThreshold,
            @NotNull Map<BusinessType, @NotNull @Positive BigDecimal> rates) {}

    /** validFrom null = now; validTo null = open-ended; replace ends earlier overlapping periods at validFrom. */
    public record ScheduleMarketPeriodRequest(@NotBlank String marketId, @NotNull @Positive Integer version,
            Instant validFrom, Instant validTo, Boolean replace) {}

    /** endAt null = now. */
    public record EndMarketPeriodRequest(Instant endAt) {}

    @GetMapping
    @Operation(summary = "List market versions and their periods", description = "Requires MARKET_MANAGE.")
    @ApiResponse(responseCode = "200", description = "Every version and period", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public MarketsOverview overview() {
        require();
        var overview = markets.overview();
        return new MarketsOverview(overview.now(),
                overview.configurations().stream().map(MarketAdministrationController::version).toList(),
                overview.activations().stream().map(a -> period(a, overview.now())).toList());
    }

    @PostMapping("/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create the next version of a market",
            description = "Requires MARKET_MANAGE. Versions are immutable: a change is always a new version, "
                    + "which is not in force until a period is scheduled for it.")
    @ApiResponse(responseCode = "201", description = "Version created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public MarketVersion createVersion(@Valid @RequestBody CreateMarketVersionRequest request) {
        var actor = require();
        var created = markets.createVersion(new NewVersion(request.marketId(), request.currency(),
                request.minimumInsuredValue(), request.maximumInsuredValue(), request.minimumPremium(),
                request.riskLoadingThreshold(), request.riskLoadingFactor(), request.manualReviewThreshold(),
                request.rates()), actor);
        return version(new StoredMarketConfiguration(created, actor, Instant.now()));
    }

    @PostMapping("/periods")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Put a market version in force for a period",
            description = "Requires MARKET_MANAGE. At most one version per currency is in force at a time "
                    + "(409 MARKET_ACTIVATION_OVERLAP); with replace, periods that started earlier end at validFrom.")
    @ApiResponse(responseCode = "201", description = "Period scheduled", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    public MarketPeriod schedule(@Valid @RequestBody ScheduleMarketPeriodRequest request) {
        var actor = require();
        var activation = markets.schedule(new MarketConfigurationId(request.marketId(), request.version()),
                request.validFrom(), request.validTo(), Boolean.TRUE.equals(request.replace()), actor);
        return period(activation, Instant.now());
    }

    @PostMapping("/periods/{id}/end")
    @Operation(summary = "End a market period early", description = "Requires MARKET_MANAGE. endAt defaults to now; "
            + "a period can only be shortened and never into the past.")
    @ApiResponse(responseCode = "200", description = "Period ended", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    public MarketPeriod end(@PathVariable UUID id, @RequestBody(required = false) EndMarketPeriodRequest request) {
        var actor = require();
        return period(markets.end(id, request == null ? null : request.endAt(), actor), Instant.now());
    }

    @DeleteMapping("/periods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a period that has not started", description = "Requires MARKET_MANAGE.")
    @ApiResponse(responseCode = "204", description = "Period cancelled")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    public void cancel(@PathVariable UUID id) {
        require();
        markets.cancel(id);
    }

    private UUID require() {
        var actor = actors.requireCurrentActor();
        authorization.requirePermission(actor, Permission.MARKET_MANAGE);
        return actor.value();
    }

    private static MarketVersion version(StoredMarketConfiguration stored) {
        MarketConfiguration m = stored.configuration();
        return new MarketVersion(m.id().marketId(), m.version(), m.currency().getCurrencyCode(),
                m.minimumInsuredValue(), m.maximumInsuredValue(), m.minimumPremium(), m.riskLoadingThreshold(),
                m.riskLoadingFactor(), m.manualReviewThreshold(), m.rates(), stored.createdAt(), stored.createdBy());
    }

    private static MarketPeriod period(MarketActivation a, Instant now) {
        return new MarketPeriod(a.id(), a.configurationId().marketId(), a.configurationId().version(),
                a.currency().getCurrencyCode(), a.validFrom(), a.validTo(), a.statusAt(now), a.createdAt(),
                a.createdBy(), a.endedAt(), a.endedBy());
    }
}
