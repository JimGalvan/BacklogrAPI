package com.backlogr.accounts.controller;

import com.backlogr.common.http.BaseController;
import com.backlogr.accounts.core.UserCore;
import com.backlogr.workspaces.core.WorkspaceCore;
import com.backlogr.accounts.domain.dto.CreateUserRequest;
import com.backlogr.accounts.domain.dto.UserResponse;
import com.backlogr.workspaces.domain.dto.WorkspaceResponse;
import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;
import java.util.UUID;

@Path("/api/v1/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Users", description = "User management operations")
@RunOnVirtualThread
public class UserController extends BaseController {

    @Inject
    UserCore userCore;

    @Inject
    WorkspaceCore workspaceCore;

    @Inject
    JsonWebToken jwt;

    @POST
    @Operation(
        summary = "Create a new user",
        description = "Registers a new user by email. The email must be unique."
    )
    @APIResponses({
        @APIResponse(
            responseCode = HttpStatus.CREATED,
            description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = UserResponse.class))
        ),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,          description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.CONFLICT,             description = HttpStatus.Description.CONFLICT),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY, description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response createUser(@Valid CreateUserRequest request) {
        Result<UserResponse> result = userCore.createUser(request);
        return toResponse(result);
    }

    @GET
    @Path("/me")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Get current user", description = "Returns the authenticated user's profile.")
    @APIResponses({
        @APIResponse(
            responseCode = HttpStatus.OK,
            description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = UserResponse.class))
        ),
        @APIResponse(responseCode = HttpStatus.UNAUTHORIZED, description = HttpStatus.Description.UNAUTHORIZED),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,    description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getMe() {
        UUID userId = UUID.fromString(jwt.getSubject());
        Result<UserResponse> result = userCore.getMe(userId);
        return toResponse(result);
    }

    @GET
    @Path("/{userId}/workspaces")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Get all workspaces a user belongs to")
    @APIResponses({
        @APIResponse(
            responseCode = HttpStatus.OK,
            description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = WorkspaceResponse.class))
        ),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,    description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.UNAUTHORIZED, description = HttpStatus.Description.UNAUTHORIZED)
    })
    public Response getUserWorkspaces(@PathParam("userId") UUID userId) {
        Result<List<WorkspaceResponse>> result = workspaceCore.getUserWorkspaces(userId);
        return toResponse(result);
    }
}
