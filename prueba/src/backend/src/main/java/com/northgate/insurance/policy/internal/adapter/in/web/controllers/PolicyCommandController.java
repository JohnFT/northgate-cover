package com.northgate.insurance.policy.internal.adapter.in.web.controllers;

import java.net.URI;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.platform.api.interfaces.EventProcessingContextResolverInterface;
import com.northgate.insurance.platform.api.interfaces.IdempotencyExecutorInterface;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyKey;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyRequest;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResponse;
import com.northgate.insurance.policy.internal.adapter.in.web.requests.CancelPolicyRequest;
import com.northgate.insurance.policy.internal.adapter.in.web.requests.EndorsePolicyRequest;
import com.northgate.insurance.policy.internal.adapter.in.web.requests.WithdrawEndorsementRequest;
import com.northgate.insurance.policy.internal.adapter.in.web.requests.WithdrawCancellationRequest;
import com.northgate.insurance.policy.internal.adapter.in.web.responses.CancelPolicyResponse;
import com.northgate.insurance.policy.internal.adapter.in.web.responses.EndorsePolicyResponse;
import com.northgate.insurance.policy.internal.adapter.in.web.responses.WithdrawEndorsementResponse;
import com.northgate.insurance.policy.internal.adapter.in.web.responses.WithdrawCancellationResponse;
import com.northgate.insurance.policy.internal.application.commands.cancel.CancelPolicyCommand;
import com.northgate.insurance.policy.internal.application.commands.cancel.CancelPolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.endorse.EndorsePolicyCommand;
import com.northgate.insurance.policy.internal.application.commands.endorse.EndorsePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawEndorsementCommand;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawCancellationCommand;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawEndorsementCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawCancellationCommandHandler;
import com.northgate.insurance.user.api.models.UserId;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Policy command endpoints. Every command requires an {@code Idempotency-Key}
 * header and runs through the Platform idempotency executor (ADR 0002).
 */
@Tag(name = "Policies")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/policies")
public class PolicyCommandController {

    /**
     * Isolation declared by the endorse, cancel and withdraw handlers; the
     * executor starts the transaction with it and the handlers join it.
     * Verified by {@code IdempotentCommandIsolationTest}.
     */
    static final Isolation COMMAND_ISOLATION = Isolation.REPEATABLE_READ;

    private final EndorsePolicyCommandHandler endorsePolicyCommandHandler;

    private final CancelPolicyCommandHandler cancelPolicyCommandHandler;

    private final WithdrawEndorsementCommandHandler withdrawEndorsementCommandHandler;
    private final WithdrawCancellationCommandHandler withdrawCancellationCommandHandler;

    private final CurrentActorProviderInterface currentActorProvider;

    private final EventProcessingContextResolverInterface eventContextResolver;

    private final AuthorizationServiceInterface authorizationService;

    private final IdempotencyExecutorInterface idempotencyExecutor;

    public PolicyCommandController(
            EndorsePolicyCommandHandler endorsePolicyCommandHandler,
            CancelPolicyCommandHandler cancelPolicyCommandHandler,
            WithdrawEndorsementCommandHandler withdrawEndorsementCommandHandler,
            WithdrawCancellationCommandHandler withdrawCancellationCommandHandler,
            CurrentActorProviderInterface currentActorProvider,
            EventProcessingContextResolverInterface eventContextResolver,
            AuthorizationServiceInterface authorizationService,
            IdempotencyExecutorInterface idempotencyExecutor) {

        this.endorsePolicyCommandHandler = endorsePolicyCommandHandler;
        this.cancelPolicyCommandHandler = cancelPolicyCommandHandler;
        this.withdrawEndorsementCommandHandler = withdrawEndorsementCommandHandler;
        this.withdrawCancellationCommandHandler = withdrawCancellationCommandHandler;
        this.currentActorProvider = currentActorProvider;
        this.eventContextResolver = eventContextResolver;
        this.authorizationService = authorizationService;
        this.idempotencyExecutor = idempotencyExecutor;
    }

    @Operation(summary = "Endorse a policy", description = "Changes the insured value from an effective date, creating a new immutable policy version and a prorated ENDORSEMENT movement (actual days, inclusive dates). Requires POLICY_ENDORSE.")
    @ApiResponse(responseCode = "201", description = "Endorsement recorded", content = @Content(mediaType = "application/json", schema = @Schema(implementation = EndorsePolicyResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed"), @Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string")) })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/endorsements")
    public ResponseEntity<byte[]> endorsePolicy(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody EndorsePolicyRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.ENDORSE_POLICY,
                performedBy,
                id,
                request,
                Permission.POLICY_ENDORSE);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new EndorsePolicyCommand(
                    id,
                    request.insuredValue(),
                    request.effectiveDate(),
                    performedBy,
                    request.reason());

            var result = endorsePolicyCommandHandler.handle(
                    command,
                    eventContext);

            var response = new EndorsePolicyResponse(
                    result.policyId(),
                    result.aggregateVersion(),
                    result.versionNumber(),
                    result.annualPremium(),
                    result.financialImpact(),
                    result.currency(),
                    result.effectiveDate());

            var location = URI.create(
                    "/api/policies/" + result.policyId());

            return IdempotencyResponse.created(location, response);

        }).toResponseEntity();
    }

    @Operation(summary = "Schedule a cancellation", description = "Schedules the cancellation of an in-force policy on an effective date and records a prorated refund (CANCELLATION movement). Requires POLICY_CANCEL.")
    @ApiResponse(responseCode = "200", description = "Cancellation scheduled", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CancelPolicyResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed") })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<byte[]> cancelPolicy(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody CancelPolicyRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.CANCEL_POLICY,
                performedBy,
                id,
                request,
                Permission.POLICY_CANCEL);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new CancelPolicyCommand(
                    id,
                    request.effectiveDate(),
                    performedBy,
                    request.reason());

            var result = cancelPolicyCommandHandler.handle(
                    command,
                    eventContext);

            var response = new CancelPolicyResponse(
                    result.policyId(),
                    result.cancellationId(),
                    result.aggregateVersion(),
                    result.status().toString(),
                    result.refund().abs(),
                    result.financialImpact(),
                    result.currency(),
                    result.effectiveDate());

            return IdempotencyResponse.ok(response);

        }).toResponseEntity();
    }

    @Operation(summary = "Withdraw a scheduled endorsement", description = "Withdraws a endorsement that is not yet effective; the premium change is reversed by a compensating ENDORSEMENT_REVERSAL movement. Requires POLICY_ENDORSE.")
    @ApiResponse(responseCode = "200", description = "Endorsement withdrawn", content = @Content(mediaType = "application/json", schema = @Schema(implementation = WithdrawEndorsementResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed") })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/endorsements/{versionNumber}/withdraw")
    public ResponseEntity<byte[]> withdrawEndorsement(
            @PathVariable("id") UUID id, @PathVariable("versionNumber") long versionNumber,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody WithdrawEndorsementRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.WITHDRAW_ENDORSEMENT,
                performedBy,
                id,
                java.util.List.of(versionNumber, request),
                Permission.POLICY_ENDORSE);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new WithdrawEndorsementCommand(
                    id, versionNumber,
                    performedBy,
                    request.reason());

            var result = withdrawEndorsementCommandHandler.handle(
                    command,
                    eventContext);

            var response = new WithdrawEndorsementResponse(
                    result.policyId(),
                    result.versionNumber(),
                    result.aggregateVersion(),
                    result.endorsementEffectiveDate(),
                    result.status(),
                    result.reversalAmount(),
                    result.financialImpact(),
                    result.currency());

            return IdempotencyResponse.ok(response);

        }).toResponseEntity();
    }

    @Operation(summary = "Withdraw a scheduled cancellation", description = "Withdraws a cancellation that is not yet effective; the refund is reversed by a compensating CANCELLATION_REVERSAL movement. Requires POLICY_WITHDRAW_CANCELLATION.")
    @ApiResponse(responseCode = "200", description = "Cancellation withdrawn", content = @Content(mediaType = "application/json", schema = @Schema(implementation = WithdrawCancellationResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed") })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/cancellation/withdraw")
    public ResponseEntity<byte[]> withdrawCancellation(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody WithdrawCancellationRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.WITHDRAW_CANCELLATION,
                performedBy,
                id,
                request,
                Permission.POLICY_WITHDRAW_CANCELLATION);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new WithdrawCancellationCommand(
                    id,
                    performedBy,
                    request.reason());

            var result = withdrawCancellationCommandHandler.handle(
                    command,
                    eventContext);

            var response = new WithdrawCancellationResponse(
                    result.policyId(),
                    result.cancellationId(),
                    result.aggregateVersion(),
                    result.cancellationEffectiveDate(),
                    result.status(),
                    result.reversalAmount(),
                    result.financialImpact(),
                    result.currency());

            return IdempotencyResponse.ok(response);

        }).toResponseEntity();
    }

    private IdempotencyRequest idempotencyRequest(
            IdempotencyKey key,
            IdempotencyOperation operation,
            UserId performedBy,
            UUID policyId,
            Object payload,
            Permission permission) {

        return new IdempotencyRequest(
                key,
                operation,
                performedBy.value(),
                COMMAND_ISOLATION,
                Map.of("policyId", policyId),
                payload,
                () -> authorizationService.requirePermission(
                        performedBy,
                        permission));
    }

    public record EndorsePreview(@NotNull @Positive BigDecimal insuredValue, @NotNull LocalDate effectiveDate) {}

    @Operation(summary = "Simulate endorsements", description = "Returns both premium breakdowns using historical market rates, the annual difference and the prorated financial impact including reconciliation. Requires POLICY_ENDORSE.")
    @ApiResponse(responseCode = "200", description = "Calculated premium impact",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = EndorsePolicyCommandHandler.Simulation.class)))
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/endorsements/simulation")
    public EndorsePolicyCommandHandler.Simulation simulateEndorse(@PathVariable("id") UUID id,
            @Valid @RequestBody EndorsePreview request) {
        return endorsePolicyCommandHandler.simulate(new EndorsePolicyCommand(id,
                request.insuredValue(), request.effectiveDate(), currentActorProvider.requireCurrentActor(), "Simulation"));
    }

    public record CancelPreview(@NotNull LocalDate effectiveDate) {}

    @Operation(summary = "Simulate cancel", description = "Read-only calculation. Requires POLICY_CANCEL.")
    @ApiResponse(responseCode = "200", description = "Calculated premium impact",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = CancelPolicyCommandHandler.CancellationSimulation.class)))
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/cancel/simulation")
    public CancelPolicyCommandHandler.CancellationSimulation simulateCancel(@PathVariable("id") UUID id,
            @Valid @RequestBody CancelPreview request) {
        return cancelPolicyCommandHandler.simulate(new CancelPolicyCommand(id,
                request.effectiveDate(), currentActorProvider.requireCurrentActor(), "Simulation"));
    }
}
