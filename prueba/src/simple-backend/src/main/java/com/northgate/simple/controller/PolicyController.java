package com.northgate.simple.controller;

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

import com.northgate.simple.bean.model.PageResult;
import com.northgate.simple.bean.model.PolicyFilter;
import com.northgate.simple.bean.request.CancelRequest;
import com.northgate.simple.bean.request.EndorseRequest;
import com.northgate.simple.bean.request.ReasonRequest;
import com.northgate.simple.bean.response.CancellationSimulationResponse;
import com.northgate.simple.bean.response.CommandResponse;
import com.northgate.simple.bean.response.EndorsementSimulationResponse;
import com.northgate.simple.bean.response.MovementResponse;
import com.northgate.simple.bean.response.PolicyDetailResponse;
import com.northgate.simple.bean.response.PolicyResponse;
import com.northgate.simple.task.policy.CancelPolicyTask;
import com.northgate.simple.task.policy.EndorsePolicyTask;
import com.northgate.simple.task.policy.GetPolicyTask;
import com.northgate.simple.task.policy.ListMovementsTask;
import com.northgate.simple.task.policy.SearchPoliciesTask;
import com.northgate.simple.task.policy.SimulateCancellationTask;
import com.northgate.simple.task.policy.SimulateEndorsementTask;
import com.northgate.simple.task.policy.WithdrawCancellationTask;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final SearchPoliciesTask search;
    private final GetPolicyTask get;
    private final ListMovementsTask movements;
    private final SimulateEndorsementTask simulateEndorsement;
    private final EndorsePolicyTask endorse;
    private final SimulateCancellationTask simulateCancellation;
    private final CancelPolicyTask cancel;
    private final WithdrawCancellationTask withdraw;

    public PolicyController(SearchPoliciesTask search, GetPolicyTask get, ListMovementsTask movements,
            SimulateEndorsementTask simulateEndorsement, EndorsePolicyTask endorse,
            SimulateCancellationTask simulateCancellation, CancelPolicyTask cancel,
            WithdrawCancellationTask withdraw) {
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
