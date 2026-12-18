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
import com.northgate.insurance.operations.internal.application.ProjectionRebuildService;
import com.northgate.insurance.operations.internal.application.ProjectionRebuildService.RebuildReport;
import com.northgate.insurance.projection.api.ProjectionAdministrationInterface;
import com.northgate.insurance.projection.api.ProjectionCheckpointSummary;
import com.northgate.insurance.projection.api.StalledAggregateSummary;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Read model monitoring and recovery. Administrators only. */
@RestController
@RequestMapping(path = "/api/operations/projections", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Projection Operations")
@SecurityRequirement(name = "bearerAuth")
public class ProjectionOperationsController {

    private final ProjectionAdministrationInterface projections;

    private final ProjectionRebuildService rebuildService;

    private final AuthorizationServiceInterface authorizationService;

    private final CurrentActorProviderInterface currentActorProvider;

    public ProjectionOperationsController(
            ProjectionAdministrationInterface projections,
            ProjectionRebuildService rebuildService,
            AuthorizationServiceInterface authorizationService,
            CurrentActorProviderInterface currentActorProvider) {

        this.projections = projections;
        this.rebuildService = rebuildService;
        this.authorizationService = authorizationService;
        this.currentActorProvider = currentActorProvider;
    }

    @GetMapping("/stalled")
    @Operation(summary = "List stalled aggregates", description = "Aggregates whose staged events have waited longer "
            + "than the stalled threshold because a version or event sequence is missing. "
            + "Requires **PROJECTION_ADMINISTER**.")
    @ApiResponse(responseCode = "200", description = "Stalled aggregates, oldest first")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public List<StalledAggregateSummary> stalled(
            @Parameter(description = "Maximum results (1-500)", example = "50")
            @RequestParam(defaultValue = "50") int limit) {

        require();

        if (limit < 1 || limit > 500) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "limit must be between 1 and 500");
        }

        return projections.findStalled(limit);
    }

    @GetMapping("/checkpoints/{aggregateId}")
    @Operation(summary = "Get projection checkpoints", description = "Last fully applied aggregate version of one "
            + "aggregate in each projection. Requires **PROJECTION_ADMINISTER**.")
    @ApiResponse(responseCode = "200", description = "Checkpoints (empty when never projected)")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public List<ProjectionCheckpointSummary> checkpoints(@PathVariable("aggregateId") UUID aggregateId) {
        require();
        return projections.findCheckpoints(aggregateId);
    }

    @PostMapping(path = "/rebuild", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Rebuild the read model", description = """
            **Destructive.** Truncates the read model and replays every integration event recorded in the \
            outbox through the idempotent projection processor. Synchronous; queries may return partial data \
            until it finishes. The request is audited (actor, time, reason). One rebuild per instance at a \
            time (409 CONCURRENT_MODIFICATION otherwise). Requires **PROJECTION_ADMINISTER**.""")
    @ApiResponse(responseCode = "200", description = "Rebuild report")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    public RebuildReport rebuild(@Valid @RequestBody OperationReasonRequest request) {
        UserId actor = require();
        return rebuildService.rebuild(actor.value(), request.reason());
    }

    private UserId require() {
        UserId actor = currentActorProvider.requireCurrentActor();
        authorizationService.requirePermission(actor, Permission.PROJECTION_ADMINISTER);
        return actor;
    }
}
