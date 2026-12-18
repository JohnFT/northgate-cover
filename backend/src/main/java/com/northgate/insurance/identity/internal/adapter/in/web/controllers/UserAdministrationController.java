package com.northgate.insurance.identity.internal.adapter.in.web.controllers;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.requests.CreateUserRequest;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.CreateUserResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.RoleResponse;
import com.northgate.insurance.identity.internal.application.commands.createuser.CreateUserCommand;
import com.northgate.insurance.identity.internal.application.commands.createuser.CreateUserCommandHandler;
import com.northgate.insurance.platform.api.interfaces.EventProcessingContextResolverInterface;
import com.northgate.insurance.platform.api.interfaces.IdempotencyExecutorInterface;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyKey;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyRequest;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResponse;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * User administration: the role catalog and user creation. Creation requires
 * an {@code Idempotency-Key} and runs through the Platform idempotency executor
 * (ADR 0002).
 */
@Tag(name = "Users")
@SecurityRequirement(name = "bearerAuth")
@RestController
public class UserAdministrationController {

    /**
     * The handler runs READ_COMMITTED and joins the executor's transaction,
     * which must start with the same isolation.
     */
    static final Isolation COMMAND_ISOLATION = Isolation.READ_COMMITTED;

    /** The audit reason of every user created here. */
    static final String CREATION_REASON = "Created by an administrator";

    private final CreateUserCommandHandler createUserCommandHandler;
    private final CurrentActorProviderInterface currentActorProvider;
    private final EventProcessingContextResolverInterface eventContextResolver;
    private final AuthorizationServiceInterface authorizationService;
    private final IdempotencyExecutorInterface idempotencyExecutor;

    public UserAdministrationController(
            CreateUserCommandHandler createUserCommandHandler,
            CurrentActorProviderInterface currentActorProvider,
            EventProcessingContextResolverInterface eventContextResolver,
            AuthorizationServiceInterface authorizationService,
            IdempotencyExecutorInterface idempotencyExecutor) {

        this.createUserCommandHandler = createUserCommandHandler;
        this.currentActorProvider = currentActorProvider;
        this.eventContextResolver = eventContextResolver;
        this.authorizationService = authorizationService;
        this.idempotencyExecutor = idempotencyExecutor;
    }

    @Operation(summary = "List the roles", description = "Every role and the permissions it grants. Requires ROLE_ASSIGN.")
    @ApiResponse(responseCode = "200", description = "Roles", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RoleResponse.class))))
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @GetMapping("/api/roles")
    public List<RoleResponse> roles() {

        authorizationService.requirePermission(
                currentActorProvider.requireCurrentActor(),
                Permission.ROLE_ASSIGN);

        return Arrays.stream(Role.values()).map(RoleResponse::of).toList();
    }

    @Operation(summary = "Create a user", description = "Creates an active user with credentials and roles. Requires USER_CREATE, CREDENTIALS_CREATE and ROLE_ASSIGN. "
            + "The identification number is the initial password: it works for a limited time and the user must change it at first sign-in. "
            + "A username, email or identification number already in use is a 409 that does not say which.")
    @ApiResponse(responseCode = "201", description = "User created", content = @Content(mediaType = "application/json", schema = @Schema(implementation = CreateUserResponse.class)), headers = { @Header(name = "Idempotency-Replayed", ref = "#/components/headers/Idempotency-Replayed"), @Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string")) })
    @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
    @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/api/users")
    public ResponseEntity<byte[]> createUser(
            @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID v4 identifying this command; reuse it unchanged on retries", schema = @Schema(type = "string", format = "uuid")) @RequestHeader(name = IdempotencyKey.HEADER_NAME, required = false) String idempotencyKey,
            @Valid @RequestBody CreateUserRequest request) {

        var key = IdempotencyKey.parse(idempotencyKey);
        var performedBy = currentActorProvider.requireCurrentActor();

        var idempotencyRequest = new IdempotencyRequest(
                key,
                IdempotencyOperation.CREATE_USER,
                performedBy.value(),
                COMMAND_ISOLATION,
                Map.of(),
                request,
                () -> authorizationService.requirePermission(performedBy, Permission.USER_CREATE));

        return idempotencyExecutor.execute(idempotencyRequest, () -> {

            var command = new CreateUserCommand(
                    request.username(),
                    request.email(),
                    request.firstName(),
                    request.lastName(),
                    request.idType(),
                    request.idNumber(),
                    request.roles(),
                    performedBy,
                    CREATION_REASON);

            var created = createUserCommandHandler.handle(
                    command,
                    eventContextResolver.resolve());

            var response = new CreateUserResponse(
                    created.userId().value(),
                    created.username(),
                    created.email(),
                    created.roles(),
                    created.initialPasswordExpiresAt());

            return IdempotencyResponse.created(
                    URI.create("/api/users/" + created.userId().value()),
                    response);

        }).toResponseEntity();
    }
}
