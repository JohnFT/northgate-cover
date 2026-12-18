package com.northgate.simple.defaults.controllers;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.models.PolicyFilter;
import com.northgate.simple.defaults.beans.request.CancelRequest;
import com.northgate.simple.defaults.beans.request.EndorseRequest;
import com.northgate.simple.defaults.beans.request.ReasonRequest;
import com.northgate.simple.defaults.beans.response.CancellationSimulationResponse;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import com.northgate.simple.defaults.beans.response.EndorsementSimulationResponse;
import com.northgate.simple.defaults.beans.response.MovementResponse;
import com.northgate.simple.defaults.beans.response.PolicyDetailResponse;
import com.northgate.simple.defaults.beans.response.PolicyResponse;
import com.northgate.simple.defaults.interfaces.CancelPolicyTaskInterface;
import com.northgate.simple.defaults.interfaces.EndorsePolicyTaskInterface;
import com.northgate.simple.defaults.interfaces.GetPolicyTaskInterface;
import com.northgate.simple.defaults.interfaces.ListMovementsTaskInterface;
import com.northgate.simple.defaults.interfaces.SearchPoliciesTaskInterface;
import com.northgate.simple.defaults.interfaces.SimulateCancellationTaskInterface;
import com.northgate.simple.defaults.interfaces.SimulateEndorsementTaskInterface;
import com.northgate.simple.defaults.interfaces.WithdrawCancellationTaskInterface;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final SearchPoliciesTaskInterface search;
    private final GetPolicyTaskInterface get;
    private final ListMovementsTaskInterface movements;
    private final SimulateEndorsementTaskInterface simulateEndorsement;
    private final EndorsePolicyTaskInterface endorse;
    private final SimulateCancellationTaskInterface simulateCancellation;
    private final CancelPolicyTaskInterface cancel;
    private final WithdrawCancellationTaskInterface withdraw;

    public PolicyController(SearchPoliciesTaskInterface search, GetPolicyTaskInterface get, ListMovementsTaskInterface movements,
            SimulateEndorsementTaskInterface simulateEndorsement, EndorsePolicyTaskInterface endorse,
            SimulateCancellationTaskInterface simulateCancellation, CancelPolicyTaskInterface cancel,
            WithdrawCancellationTaskInterface withdraw) {
        this.search = search;
        this.get = get;
        this.movements = movements;
        this.simulateEndorsement = simulateEndorsement;
        this.endorse = endorse;
        this.simulateCancellation = simulateCancellation;
        this.cancel = cancel;
        this.withdraw = withdraw;
    }

    @GetMapping
    public PageResult<PolicyResponse> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String policyNumber,
            @RequestParam(required = false) String businessName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Paging.check(page, size);
        return search.execute(new PolicyFilter(status, policyNumber, businessName), page, size);
    }

    @GetMapping("/{id}")
    public PolicyDetailResponse get(@PathVariable UUID id) {
        return get.execute(id);
    }

    @GetMapping("/{id}/movements")
    public PageResult<MovementResponse> movements(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        Paging.check(page, size);
        return movements.execute(id, page, size);
    }

    @PostMapping("/{id}/endorsements/simulations")
    public EndorsementSimulationResponse simulateEndorsement(@PathVariable UUID id,
            @Valid @RequestBody EndorseRequest request) {
        return simulateEndorsement.execute(id, request.insuredValue(), request.effectiveDate());
    }

    @PostMapping("/{id}/endorsements")
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public CommandResponse endorse(@PathVariable UUID id, @Valid @RequestBody EndorseRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return endorse.execute(id, request, Actor.of(jwt));
    }

    @PostMapping("/{id}/cancellations/simulations")
    public CancellationSimulationResponse simulateCancellation(@PathVariable UUID id,
            @Valid @RequestBody CancelRequest request) {
        return simulateCancellation.execute(id, request.effectiveDate());
    }

    @PostMapping("/{id}/cancellations")
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public CommandResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return cancel.execute(id, request, Actor.of(jwt));
    }

    @PostMapping("/{id}/cancellations/withdrawal")
    @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
    public CommandResponse withdraw(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return withdraw.execute(id, request.reason(), Actor.of(jwt));
    }
}
