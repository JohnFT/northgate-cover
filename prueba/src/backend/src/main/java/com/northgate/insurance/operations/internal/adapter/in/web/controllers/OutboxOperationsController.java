package com.northgate.insurance.operations.internal.adapter.in.web.controllers;

import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.operations.internal.adapter.in.web.requests.OperationReasonRequest;
import com.northgate.insurance.platform.api.interfaces.OutboxAdministrationInterface;
import com.northgate.insurance.platform.api.models.outbox.OutboxMessageSummary;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayRequest;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayResult;
import com.northgate.insurance.platform.api.models.outbox.OutboxStatusSummary;
import com.northgate.insurance.user.api.models.UserId;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Outbox inspection and authorized manual replay. Administrators only. */
@RestController
@RequestMapping(path = "/api/operations/outbox", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Outbox Operations")
@SecurityRequirement(name = "bearerAuth")
public class OutboxOperationsController {

    private final OutboxAdministrationInterface outboxAdministration;

    private final AuthorizationServiceInterface authorizationService;

    private final CurrentActorProviderInterface currentActorProvider;

    public OutboxOperationsController(
            OutboxAdministrationInterface outboxAdministration,
            AuthorizationServiceInterface authorizationService,
            CurrentActorProviderInterface currentActorProvider) {

        this.outboxAdministration = outboxAdministration;
        this.authorizationService = authorizationService;
        this.currentActorProvider = currentActorProvider;
    }

    @GetMapping
    @Operation(summary = "Outbox status", description = "Message counts by publication status, age of the oldest "
            + "unpublished message and whether this instance runs the publisher. Requires **OUTBOX_READ**.")
    @ApiResponse(responseCode = "200", description = "Outbox status")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public OutboxStatusSummary status() {
        require(Permission.OUTBOX_READ);
        return outboxAdministration.status();
    }

    @GetMapping("/failed")
    @Operation(summary = "List FAILED messages", description = "Envelope metadata and last error of messages that "
            + "exhausted their publication attempts or failed permanently, oldest first. Payloads are never "
            + "exposed. Requires **OUTBOX_READ**.")
    @ApiResponse(responseCode = "200", description = "Failed messages")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public List<OutboxMessageSummary> failed(
            @Parameter(description = "Maximum results (1-200)", example = "50")
            @RequestParam(defaultValue = "50") int limit) {
        require(Permission.OUTBOX_READ);
        return outboxAdministration.findFailed(limit);
    }

    @PostMapping(path = "/{eventId}/replay", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Replay a FAILED message", description = """
            Resets one FAILED message to PENDING with a fresh attempt budget. The event id and the immutable \
            event content are preserved; the payload cannot be modified. An immutable audit record with the \
            actor, time, reason, previous attempts and previous error is written in the same transaction. \
            Requires **OUTBOX_REPLAY**.

            Audit-only events (routing keys `user.*` and `identity.*`, including rows retired with \
            RETIRED_ROUTE) are never replayable: 409 OUTBOX_MESSAGE_NOT_REPLAYABLE. The failed-message list \
            flags each message with `replayable`.

            Naturally idempotent: replaying a message that is no longer FAILED returns 409 \
            OUTBOX_MESSAGE_NOT_FAILED, so no Idempotency-Key is needed.""")
    @ApiResponse(responseCode = "200", description = "Message replayed")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    public OutboxReplayResult replay(
            @PathVariable("eventId") UUID eventId,
            @Valid @RequestBody OperationReasonRequest request) {

        UserId actor = require(Permission.OUTBOX_REPLAY);

        return outboxAdministration.replay(new OutboxReplayRequest(eventId, actor.value(), request.reason()));
    }

    private UserId require(Permission permission) {
        UserId actor = currentActorProvider.requireCurrentActor();
        authorizationService.requirePermission(actor, permission);
        return actor;
    }
}
