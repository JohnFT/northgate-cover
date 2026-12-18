package com.northgate.insurance.policy.internal.adapter.in.web.controllers;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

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
import com.northgate.insurance.policy.internal.adapter.in.web.requests.IssuePolicyRequest;
import com.northgate.insurance.policy.internal.adapter.in.web.responses.IssuePolicyResponse;
import com.northgate.insurance.policy.internal.application.commands.issue.IssuePolicyCommand;
import com.northgate.insurance.policy.internal.application.commands.issue.IssuePolicyCommandHandler;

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
 * Policy issuance endpoint. Requires an {@code Idempotency-Key} header and
 * runs through the Platform idempotency executor (ADR 0002).
 */
@Tag(name = "Policies")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/quotes")
public class PolicyIssuanceController {

    /**
     * Isolation declared by {@code IssuePolicyCommandHandler}; the executor
     * starts the transaction with it and the handler joins it. Verified by
     * {@code IdempotentCommandIsolationTest}.
     */
    static final Isolation COMMAND_ISOLATION = Isolation.REPEATABLE_READ;

    private final IssuePolicyCommandHandler issuePolicyCommandHandler;

    private final CurrentActorProviderInterface currentActorProvider;

    private final EventProcessingContextResolverInterface eventContextResolver;

    private final AuthorizationServiceInterface authorizationService;

    private final IdempotencyExecutorInterface idempotencyExecutor;

    public PolicyIssuanceController(
            IssuePolicyCommandHandler issuePolicyCommandHandler,
            CurrentActorProviderInterface currentActorProvider,
            EventProcessingContextResolverInterface eventContextResolver,
            AuthorizationServiceInterface authorizationService,
            IdempotencyExecutorInterface idempotencyExecutor) {

        this.issuePolicyCommandHandler = issuePolicyCommandHandler;
        this.currentActorProvider = currentActorProvider;
        this.eventContextResolver = eventContextResolver;
        this.authorizationService = authorizationService;
        this.idempotencyExecutor = idempotencyExecutor;
    }

    @Operation(summary = "Issue a policy from a quote", description = "Issues a policy from a valid, unexpired quote (approved when review was required). Requires POLICY_ISSUE. Charges the full annual premium as an ISSUE ledger movement. A quote is issued at most once.")
    @ApiResponse(responseCode = "201", description = "Policy issued", content = @Content(mediaType = "application/json", schema = @Schema(implementation = IssuePolicyResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed"), @Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string")) })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/issue")
    public ResponseEntity<byte[]> issuePolicy(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody IssuePolicyRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);

        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = new IdempotencyRequest(
                key,
                IdempotencyOperation.ISSUE_POLICY,
                performedBy.value(),
                COMMAND_ISOLATION,
                Map.of("quoteId", id),
                request,
                () -> authorizationService.requirePermission(
                        performedBy,
                        Permission.POLICY_ISSUE));

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new IssuePolicyCommand(
                    id,
                    performedBy,
                    request.reason());

            var result = issuePolicyCommandHandler.handle(
                    command,
                    eventContext);

            var response = new IssuePolicyResponse(
                    result.policyId(),
                    result.aggregateVersion());

            var location = URI.create(
                    "/api/policies/" + result.policyId());

            return IdempotencyResponse.created(location, response);

        }).toResponseEntity();
    }
}
