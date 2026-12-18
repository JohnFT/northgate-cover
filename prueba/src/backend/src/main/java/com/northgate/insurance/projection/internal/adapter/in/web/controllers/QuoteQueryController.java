package com.northgate.insurance.projection.internal.adapter.in.web.controllers;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummaryView;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;
import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.projection.internal.adapter.configuration.ProjectionProperties;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.PageResponse;
import com.northgate.insurance.projection.internal.adapter.in.web.responses.QuoteViewResponse;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSearchCriteria;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteStatus;
import com.northgate.insurance.projection.internal.application.services.QuoteReadModelQueryService;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Read-only quote queries over the CQRS read model (ADR 0003). Requires
 * {@code QUOTE_READ}. Results are eventually consistent with commands.
 */
@RestController
@RequestMapping(path = "/api/quotes", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Quotations")
@SecurityRequirement(name = "bearerAuth")
public class QuoteQueryController {

    private final QuoteReadModelQueryService queryService;

    private final AuthorizationServiceInterface authorizationService;

    private final CurrentActorProviderInterface currentActorProvider;

    private final ProjectionProperties properties;

    private final UserServiceInterface users;

    public QuoteQueryController(
            QuoteReadModelQueryService queryService,
            AuthorizationServiceInterface authorizationService,
            CurrentActorProviderInterface currentActorProvider,
            ProjectionProperties properties,
            UserServiceInterface users) {

        this.queryService = queryService;
        this.authorizationService = authorizationService;
        this.currentActorProvider = currentActorProvider;
        this.properties = properties;
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "Search quotes", description = """
            Paginated quote search over the read model, newest first (createdAt DESC, quoteId DESC).

            Requires permission **QUOTE_READ**. `status=EXPIRED` is derived from the validity end at query time. \
            `businessName` is a case-insensitive prefix match.""")
    @ApiResponse(responseCode = "200", description = "Page of quotes")
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    public PageResponse<QuoteViewResponse> search(
            @Parameter(description = "OPEN, ISSUED or EXPIRED") @RequestParam(required = false) String status,
            @Parameter(description = "NOT_REQUIRED, PENDING, APPROVED or REJECTED. Repeat or comma-separate values. APPROVED/REJECTED alone sort by reviewedAt DESC, quoteId DESC.")
            @RequestParam(required = false) List<String> reviewStatus,
            @Parameter(description = "Only open quotes eligible for issuance today")
            @RequestParam(required = false) Boolean readyToIssue,
            @Parameter(description = "OFFICE, RETAIL_SHOP, RESTAURANT or WORKSHOP")
            @RequestParam(required = false) String businessType,
            @Parameter(description = "Case-insensitive business name prefix")
            @RequestParam(required = false) String businessName,
            @RequestParam(required = false) String businessIdNumber,
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default 20, maximum 100)", example = "20")
            @RequestParam(required = false) Integer size) {

        requirePermission();

        var criteria = new QuoteSearchCriteria(
                QueryParameters.enumValue("status", status, QuoteStatus.class),
                reviewStatus == null ? null : reviewStatus.stream()
                        .flatMap(value -> Arrays.stream(value.split(",")))
                        .map(value -> QueryParameters.enumValue("reviewStatus", value, QuoteReviewStatus.class))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()),
                QueryParameters.text("businessType", businessType),
                QueryParameters.text("businessName", businessName),
                QueryParameters.text("businessIdNumber", businessIdNumber),
                Boolean.TRUE.equals(readyToIssue));

        var pageQuery = QueryParameters.page(page, size,
                properties.query().defaultPageSize(), properties.query().maxPageSize());

        return PageResponse.of(queryService.search(criteria, pageQuery), this::response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a quote", description = """
            Projected quote by id. Requires permission **QUOTE_READ**.

            A quote created moments ago may not be projected yet (404 QUOTE_NOT_FOUND): poll with bounded \
            backoff until it appears and `projectedAggregateVersion` >= the version returned by the command.""")
    @ApiResponse(responseCode = "200", description = "Projected quote")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    public QuoteViewResponse findById(@PathVariable("id") UUID id) {

        requirePermission();

        return queryService.findById(id)
                .map(this::response)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.QUOTE_NOT_FOUND,
                        "Quote " + id + " is not available in the read model",
                        Map.of("quoteId", id.toString())));
    }

    /** Names are looked up here: only the web adapter may use the user module. */
    private QuoteViewResponse response(QuoteSummaryView view) {
        return QuoteViewResponse.of(view, fullName(view.createdBy()), fullName(view.reviewedBy()));
    }

    private String fullName(UUID userId) {
        return userId == null ? null
                : users.findById(new UserId(userId)).map(UserInformation::fullName).orElse(null);
    }

    private void requirePermission() {
        authorizationService.requirePermission(currentActorProvider.requireCurrentActor(), Permission.QUOTE_READ);
    }
}
