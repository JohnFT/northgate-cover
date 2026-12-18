package com.northgate.insurance.quotation.internal.adapter.in.web.controllers;

import java.net.URI;
import java.time.Duration;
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
import com.northgate.insurance.quotation.internal.adapter.in.web.requests.ApproveQuoteRequest;
import com.northgate.insurance.quotation.internal.adapter.in.web.requests.CreateQuoteRequest;
import com.northgate.insurance.quotation.internal.adapter.in.web.requests.RejectQuoteRequest;
import com.northgate.insurance.quotation.internal.adapter.in.web.responses.ApproveQuoteResponse;
import com.northgate.insurance.quotation.internal.adapter.in.web.responses.CreateQuoteResponse;
import com.northgate.insurance.quotation.internal.adapter.in.web.responses.RejectQuoteResponse;
import com.northgate.insurance.quotation.internal.application.commands.approvequote.ApproveQuoteCommand;
import com.northgate.insurance.quotation.internal.application.commands.approvequote.ApproveQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.createquote.CreateQuoteCommand;
import com.northgate.insurance.quotation.internal.application.commands.createquote.CreateQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.rejectquote.RejectQuoteCommand;
import com.northgate.insurance.quotation.internal.application.commands.rejectquote.RejectQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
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
 * Quote command endpoints. Every command requires an {@code Idempotency-Key}
 * header and runs through the Platform idempotency executor (ADR 0002).
 */
@Tag(name = "Quotations")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/quotes")
public class QuoteCommandController {

    /**
     * Isolation of the quote command transactions. The quote handlers declare
     * the default isolation ({@code jakarta.transaction.Transactional}) and
     * join the executor's transaction, so it must start with the same one.
     * Verified by {@code IdempotentCommandIsolationTest}.
     */
    static final Isolation COMMAND_ISOLATION = Isolation.DEFAULT;

    private final CreateQuoteCommandHandler createQuoteCommandHandler;
    private final ApproveQuoteCommandHandler approveQuoteCommandHandler;
    private final RejectQuoteCommandHandler rejectQuoteCommandHandler;

    private final CurrentActorProviderInterface currentActorProvider;
    private final EventProcessingContextResolverInterface eventContextResolver;
    private final AuthorizationServiceInterface authorizationService;
    private final IdempotencyExecutorInterface idempotencyExecutor;

    public QuoteCommandController(
            CreateQuoteCommandHandler createQuoteCommandHandler,
            ApproveQuoteCommandHandler approveQuoteCommandHandler,
            RejectQuoteCommandHandler rejectQuoteCommandHandler,
            CurrentActorProviderInterface currentActorProvider,
            EventProcessingContextResolverInterface eventContextResolver,
            AuthorizationServiceInterface authorizationService,
            IdempotencyExecutorInterface idempotencyExecutor) {

        this.createQuoteCommandHandler = createQuoteCommandHandler;
        this.approveQuoteCommandHandler = approveQuoteCommandHandler;
        this.rejectQuoteCommandHandler = rejectQuoteCommandHandler;
        this.currentActorProvider = currentActorProvider;
        this.eventContextResolver = eventContextResolver;
        this.authorizationService = authorizationService;
        this.idempotencyExecutor = idempotencyExecutor;
    }

    @Operation(summary = "Create a quote", description = "Rates the business with the active market configuration and creates an OPEN quote. Requires QUOTE_CREATE. High-risk combinations are routed to manual review.")
    @ApiResponse(responseCode = "201", description = "Quote created", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CreateQuoteResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed"), @Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string")) })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping
    public ResponseEntity<byte[]> createQuote(
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody CreateQuoteRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.CREATE_QUOTE,
                performedBy,
                Map.of(),
                request,
                Permission.QUOTE_CREATE);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var validityDuration = request.validityDays() == null
                    ? null
                    : Duration.ofDays(request.validityDays());

            var command = new CreateQuoteCommand(
                    request.businessName(),
                    request.businessIdType(), request.businessIdNumber(), request.currency(),
                    request.businessType(),
                    request.insuredValue(),
                    request.startDate(),
                    validityDuration,
                    performedBy,
                    request.reason());

            var result = createQuoteCommandHandler.handle(
                    command,
                    eventContext);

            var response = new CreateQuoteResponse(
                    result.quoteId(),
                    result.aggregateVersion());

            var location = URI.create(
                    "/api/quotes/" + result.quoteId());

            return IdempotencyResponse.created(location, response);

        }).toResponseEntity();
    }

    @Operation(summary = "Approve a quote under review", description = "Approves a quote whose review is PENDING. Requires QUOTE_APPROVE. The reason is recorded in the audit log.")
    @ApiResponse(responseCode = "200", description = "Quote approved", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApproveQuoteResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed") })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/approve")
    public ResponseEntity<byte[]> approveQuote(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody ApproveQuoteRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.APPROVE_QUOTE,
                performedBy,
                Map.of("quoteId", id),
                request,
                Permission.QUOTE_APPROVE);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new ApproveQuoteCommand(
                    QuoteId.of(id.toString()),
                    performedBy,
                    request.reason());

            var result = approveQuoteCommandHandler.handle(
                    command,
                    eventContext);

            var response = new ApproveQuoteResponse(
                    result.quoteId(),
                    result.aggregateVersion());

            return IdempotencyResponse.ok(response);

        }).toResponseEntity();
    }

    @Operation(summary = "Reject a quote under review", description = "Rejects a quote whose review is PENDING; it can no longer be issued. Requires QUOTE_REJECT. The reason is recorded in the audit log.")
    @ApiResponse(responseCode = "200", description = "Quote rejected", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RejectQuoteResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed") })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/{id}/reject")
    public ResponseEntity<byte[]> rejectQuote(
            @PathVariable("id") UUID id,
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody RejectQuoteRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = idempotencyRequest(
                key,
                IdempotencyOperation.REJECT_QUOTE,
                performedBy,
                Map.of("quoteId", id),
                request,
                Permission.QUOTE_REJECT);

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var eventContext = eventContextResolver.resolve();

            var command = new RejectQuoteCommand(
                    QuoteId.of(id.toString()),
                    performedBy,
                    request.reason());

            var result = rejectQuoteCommandHandler.handle(
                    command,
                    eventContext);

            var response = new RejectQuoteResponse(
                    result.quoteId(),
                    result.aggregateVersion());

            return IdempotencyResponse.ok(response);

        }).toResponseEntity();
    }

    private IdempotencyRequest idempotencyRequest(
            IdempotencyKey key,
            IdempotencyOperation operation,
            UserId performedBy,
            Map<String, Object> resourceIdentifiers,
            Object payload,
            Permission permission) {

        return new IdempotencyRequest(
                key,
                operation,
                performedBy.value(),
                COMMAND_ISOLATION,
                resourceIdentifiers,
                payload,
                () -> authorizationService.requirePermission(
                        performedBy,
                        permission));
    }
}
