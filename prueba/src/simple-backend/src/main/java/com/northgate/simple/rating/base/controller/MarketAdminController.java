package com.northgate.simple.rating.base.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.rating.base.dto.request.CreateMarketVersionRequest;
import com.northgate.simple.rating.base.dto.request.EndMarketPeriodRequest;
import com.northgate.simple.rating.base.dto.request.ScheduleMarketPeriodRequest;
import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.base.interfaces.CancelMarketPeriodTaskInterface;
import com.northgate.simple.rating.base.interfaces.CreateMarketVersionTaskInterface;
import com.northgate.simple.rating.base.interfaces.EndMarketPeriodTaskInterface;
import com.northgate.simple.rating.base.interfaces.GetMarketsOverviewTaskInterface;
import com.northgate.simple.rating.base.interfaces.ScheduleMarketPeriodTaskInterface;
import com.northgate.simple.shared.web.Actor;

import jakarta.validation.Valid;

/** Market versions and their periods in force: the main backend's /api/markets. */
@RestController
@RequestMapping("/api/markets")
@PreAuthorize("hasAuthority('MARKET_MANAGE')")
public class MarketAdminController {

    private final GetMarketsOverviewTaskInterface overview;
    private final CreateMarketVersionTaskInterface createVersion;
    private final ScheduleMarketPeriodTaskInterface schedule;
    private final EndMarketPeriodTaskInterface end;
    private final CancelMarketPeriodTaskInterface cancel;

    public MarketAdminController(GetMarketsOverviewTaskInterface overview,
            CreateMarketVersionTaskInterface createVersion, ScheduleMarketPeriodTaskInterface schedule,
            EndMarketPeriodTaskInterface end, CancelMarketPeriodTaskInterface cancel) {
        this.overview = overview;
        this.createVersion = createVersion;
        this.schedule = schedule;
        this.end = end;
        this.cancel = cancel;
    }

    @GetMapping
    public MarketsOverviewResponse overview() {
        return overview.execute();
    }

    @PostMapping("/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public MarketsOverviewResponse.Version createVersion(@Valid @RequestBody CreateMarketVersionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return createVersion.execute(request, Actor.of(jwt));
    }

    @PostMapping("/periods")
    @ResponseStatus(HttpStatus.CREATED)
    public MarketsOverviewResponse.Period schedule(@Valid @RequestBody ScheduleMarketPeriodRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return schedule.execute(request, Actor.of(jwt));
    }

    @PostMapping("/periods/{id}/end")
    public MarketsOverviewResponse.Period end(@PathVariable UUID id,
            @RequestBody(required = false) EndMarketPeriodRequest request, @AuthenticationPrincipal Jwt jwt) {
        return end.execute(id, request == null ? null : request.endAt(), Actor.of(jwt));
    }

    @DeleteMapping("/periods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable UUID id) {
        cancel.execute(id);
    }
}
