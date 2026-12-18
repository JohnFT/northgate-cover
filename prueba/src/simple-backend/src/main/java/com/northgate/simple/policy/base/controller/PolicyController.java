package com.northgate.simple.policy.base.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.policy.base.dto.request.CancelPolicyRequest;
import com.northgate.simple.policy.base.dto.request.CancelPreviewRequest;
import com.northgate.simple.policy.base.dto.request.EndorsePolicyRequest;
import com.northgate.simple.policy.base.dto.request.EndorsePreviewRequest;
import com.northgate.simple.policy.base.dto.response.CancelPolicyResponse;
import com.northgate.simple.policy.base.dto.response.CancellationSimulationResponse;
import com.northgate.simple.policy.base.dto.response.EndorsePolicyResponse;
import com.northgate.simple.policy.base.dto.response.EndorsementSimulationResponse;
import com.northgate.simple.policy.base.dto.response.PolicyDetailsResponse;
import com.northgate.simple.policy.base.dto.response.PolicySummaryResponse;
import com.northgate.simple.policy.base.dto.response.WithdrawEndorsementResponse;
import com.northgate.simple.policy.base.dto.response.WithdrawCancellationResponse;
import com.northgate.simple.policy.base.interfaces.CancelPolicyTaskInterface;
import com.northgate.simple.policy.base.interfaces.EndorsePolicyTaskInterface;
import com.northgate.simple.policy.base.interfaces.GetPolicyTaskInterface;
import com.northgate.simple.policy.base.interfaces.SearchPoliciesTaskInterface;
import com.northgate.simple.policy.base.interfaces.SimulateCancellationTaskInterface;
import com.northgate.simple.policy.base.interfaces.SimulateEndorsementTaskInterface;
import com.northgate.simple.policy.base.interfaces.WithdrawEndorsementTaskInterface;
import com.northgate.simple.policy.base.interfaces.WithdrawCancellationTaskInterface;
import com.northgate.simple.policy.common.model.PolicyFilter;
import com.northgate.simple.shared.constants.Enums.BusinessType;
import com.northgate.simple.shared.constants.Enums.PolicyStatus;
import com.northgate.simple.shared.dto.ReasonRequest;
import com.northgate.simple.shared.model.PageResult;
import com.northgate.simple.shared.web.Actor;
import com.northgate.simple.shared.web.Paging;

import jakarta.validation.Valid;

/** Policy endpoints with the main backend's paths. Idempotency-Key is accepted and ignored. */
@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final SearchPoliciesTaskInterface search;
    private final GetPolicyTaskInterface get;
    private final SimulateEndorsementTaskInterface simulateEndorsement;
    private final EndorsePolicyTaskInterface endorse;
    private final SimulateCancellationTaskInterface simulateCancellation;
    private final CancelPolicyTaskInterface cancel;
    private final WithdrawEndorsementTaskInterface withdrawal;
    private final WithdrawCancellationTaskInterface withdraw;

    public PolicyController(SearchPoliciesTaskInterface search, GetPolicyTaskInterface get,
            SimulateEndorsementTaskInterface simulateEndorsement, EndorsePolicyTaskInterface endorse,
            SimulateCancellationTaskInterface simulateCancellation, CancelPolicyTaskInterface cancel,
            WithdrawEndorsementTaskInterface withdrawal, WithdrawCancellationTaskInterface withdraw) {
        this.search = search;
        this.get = get;
        this.simulateEndorsement = simulateEndorsement;
        this.endorse = endorse;
        this.simulateCancellation = simulateCancellation;
        this.cancel = cancel;
        this.withdrawal = withdrawal;
        this.withdraw = withdraw;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('POLICY_READ')")
    public PageResult<PolicySummaryResponse> search(
            @RequestParam(required = false) PolicyStatus status,
            @RequestParam(required = false) String policyNumber,
            @RequestParam(required = false) String businessName,
            @RequestParam(required = false) BusinessType businessType,
            @RequestParam(required = false) UUID quoteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Paging.check(page, size);
        return search.execute(new PolicyFilter(status == null ? null : status.name(), blankToNull(policyNumber),
                blankToNull(businessName), businessType == null ? null : businessType.name(), quoteId, asOf),
                page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('POLICY_READ')")
    public PolicyDetailsResponse get(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return get.execute(id, asOf);
    }

    @PostMapping("/{id}/endorsements/simulation")
    @PreAuthorize("hasAuthority('POLICY_ENDORSE')")
    public EndorsementSimulationResponse simulateEndorsement(@PathVariable UUID id,
            @Valid @RequestBody EndorsePreviewRequest request) {
        return simulateEndorsement.execute(id, request.insuredValue(), request.effectiveDate());
    }

    @PostMapping("/{id}/endorsements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('POLICY_ENDORSE')")
    public EndorsePolicyResponse endorse(@PathVariable UUID id, @Valid @RequestBody EndorsePolicyRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return endorse.execute(id, request, Actor.of(jwt));
    }

    @PostMapping("/{id}/cancel/simulation")
    @PreAuthorize("hasAuthority('POLICY_CANCEL')")
    public CancellationSimulationResponse simulateCancellation(@PathVariable UUID id,
            @Valid @RequestBody CancelPreviewRequest request) {
        return simulateCancellation.execute(id, request.effectiveDate());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('POLICY_CANCEL')")
    public CancelPolicyResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelPolicyRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return cancel.execute(id, request, Actor.of(jwt));
    }

    @PostMapping("/{id}/endorsements/{versionNumber}/withdraw")
    @PreAuthorize("hasAuthority('POLICY_ENDORSE')")
    public WithdrawEndorsementResponse withdrawEndorsement(@PathVariable long versionNumber, @org.springframework.web.bind.annotation.RequestHeader("Idempotency-Key") UUID key, @PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return withdrawal.execute(id, versionNumber, key, request.reason(), Actor.of(jwt));
    }

    @PostMapping("/{id}/cancellation/withdraw")
    @PreAuthorize("hasAuthority('POLICY_WITHDRAW_CANCELLATION')")
    public WithdrawCancellationResponse withdraw(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return withdraw.execute(id, request.reason(), Actor.of(jwt));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
