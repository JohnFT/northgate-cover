package com.northgate.insurance.projection.internal.adapter.in.web.controllers;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.projection.internal.adapter.configuration.ProjectionProperties;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.PageResponse;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.PolicyDetailsResponse;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.PolicySummaryResponse;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.PremiumMovementResponse;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySearchCriteria;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyStatus;
import com.northgate.insurance.projection.internal.application.services.PolicyReadModelQueryService;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Read-only policy queries over the CQRS read model (ADR 0003). Requires
 * {@code POLICY_READ}. Statuses are evaluated for a business date (default:
 * today in the configured business time zone).
 */
@RestController
@RequestMapping(path = "/api/policies", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Policies")
@SecurityRequirement(name = "bearerAuth")
public class PolicyQueryController {

    private final PolicyReadModelQueryService queryService;

    private final AuthorizationServiceInterface authorizationService;

    private final CurrentActorProviderInterface currentActorProvider;

    private final ProjectionProperties properties;

    public PolicyQueryController(
            PolicyReadModelQueryService queryService,
            AuthorizationServiceInterface authorizationService,
            CurrentActorProviderInterface currentActorProvider,
            ProjectionProperties properties) {

        this.queryService = queryService;
        this.authorizationService = authorizationService;
        this.currentActorProvider = currentActorProvider;
        this.properties = properties;
    }

    @GetMapping
    @Operation(summary = "Search policies", description = """
            Paginated policy search, newest first (issuedAt DESC, policyId DESC). Requires **POLICY_READ**.

            * `policyNumber`: exact match.
            * `businessName`: case-insensitive prefix.
            * `status`: evaluated for `asOf`. **ACTIVE means "in force"** and also returns policies whose \
            cancellation is scheduled for a later date (their displayed status is CANCELLATION_SCHEDULED). \
            The other values match the displayed status exactly.""")
    @ApiResponse(responseCode = "200", description = "Page of policies")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public PageResponse<PolicySummaryResponse> search(
            @Parameter(description = "PENDING, ACTIVE, CANCELLATION_SCHEDULED, CANCELLED or EXPIRED")
            @RequestParam(required = false) String status,
            @Parameter(description = "Exact policy number", example = "POL-2027-000123")
            @RequestParam(required = false) String policyNumber,
            @Parameter(description = "Case-insensitive business name prefix")
            @RequestParam(required = false) String businessName,
            @Parameter(description = "OFFICE, RETAIL_SHOP, RESTAURANT or WORKSHOP")
            @RequestParam(required = false) String businessType,
            @Parameter(description = "Policy issued from this quote") @RequestParam(required = false) UUID quoteId,
            @Parameter(description = "Business date for status evaluation (ISO-8601, default today)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default 20, maximum 100)", example = "20")
            @RequestParam(required = false) Integer size) {

        requirePermission();

        var criteria = new PolicySearchCriteria(
                QueryParameters.enumValue("status", status, PolicyStatus.class),
                QueryParameters.text("businessType", businessType),
                QueryParameters.text("businessName", businessName),
                QueryParameters.text("policyNumber", policyNumber),
                quoteId);

        var pageQuery = QueryParameters.page(page, size,
                properties.query().defaultPageSize(), properties.query().maxPageSize());

        return PageResponse.of(queryService.search(criteria, pageQuery, businessDate(asOf)),
                PolicySummaryResponse::of);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get policy details", description = """
            Policy summary evaluated for `asOf`, latest cancellation and complete version history. \
            Requires **POLICY_READ**. A policy issued moments ago may not be projected yet (404).""")
    @ApiResponse(responseCode = "200", description = "Projected policy")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    public PolicyDetailsResponse findById(
            @PathVariable("id") UUID id,
            @Parameter(description = "Business date for status evaluation (ISO-8601, default today)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {

        requirePermission();

        return queryService.findDetails(id, businessDate(asOf))
                .map(PolicyDetailsResponse::of)
                .orElseThrow(() -> notFound(id));
    }

    @GetMapping("/{id}/movements")
    @Operation(summary = "List premium movements", description = """
            Immutable financial movement history of a policy, in ledger order (aggregate version, creation \
            time). Requires **POLICY_READ**.""")
    @ApiResponse(responseCode = "200", description = "Page of movements")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    public PageResponse<PremiumMovementResponse> findMovements(
            @PathVariable("id") UUID id,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default 20, maximum 100)", example = "20")
            @RequestParam(required = false) Integer size) {

        requirePermission();

        var pageQuery = QueryParameters.page(page, size,
                properties.query().defaultPageSize(), properties.query().maxPageSize());

        if (queryService.findSummary(id, queryService.today()).isEmpty()) {
            throw notFound(id);
        }

        return PageResponse.of(queryService.findMovements(id, pageQuery), PremiumMovementResponse::of);
    }

    private LocalDate businessDate(LocalDate asOf) {
        return asOf == null ? queryService.today() : asOf;
    }

    private void requirePermission() {
        authorizationService.requirePermission(currentActorProvider.requireCurrentActor(), Permission.POLICY_READ);
    }

    private static BusinessException notFound(UUID id) {
        return new BusinessException(
                ErrorCode.POLICY_NOT_FOUND,
                "Policy " + id + " is not available in the read model",
                Map.of("policyId", id.toString()));
    }
}
