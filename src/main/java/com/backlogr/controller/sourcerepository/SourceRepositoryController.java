package com.backlogr.controller.sourcerepository;

import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import com.backlogr.controller.BaseController;
import com.backlogr.core.repository.SourceRepositoryCore;
import com.backlogr.domain.dto.repository.AddSourceRepositoryRequest;
import com.backlogr.domain.dto.repository.SourceRepositoryResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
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

import java.util.UUID;

@Path("/api/v1/workspaces/{workspaceId}/repositories")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Repositories", description = "Connect code repositories to a workspace")
@Authenticated
@SecurityRequirement(name = "jwt")
@RunOnVirtualThread
public class SourceRepositoryController extends BaseController {

    @Inject
    SourceRepositoryCore sourceRepositoryCore;

    @Inject
    JsonWebToken jwt;

    @POST
    @Operation(
        summary = "Add a repository to a workspace",
        description = "The provider is inferred from the URL host and matched to the user's connected token. The repository is fetched and stored with status CONNECTED; profiling is a separate action."
    )
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED, description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = SourceRepositoryResponse.class))),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,          description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,            description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,            description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.CONFLICT,             description = HttpStatus.Description.CONFLICT),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY, description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response addSourceRepository(@PathParam("workspaceId") UUID workspaceId, @Valid AddSourceRepositoryRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Result<SourceRepositoryResponse> result = sourceRepositoryCore.addSourceRepository(userId, workspaceId, request);
        return toResponse(result);
    }

    @GET
    @Operation(summary = "List repositories connected to a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = SourceRepositoryResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response listRepositories(@PathParam("workspaceId") UUID workspaceId) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return toResponse(sourceRepositoryCore.listRepositories(userId, workspaceId));
    }

    @GET
    @Path("/{repositoryId}")
    @Operation(summary = "Get a single repository")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = SourceRepositoryResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getRepository(@PathParam("workspaceId") UUID workspaceId, @PathParam("repositoryId") UUID repositoryId) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return toResponse(sourceRepositoryCore.getRepository(userId, workspaceId, repositoryId));
    }

    @DELETE
    @Path("/{repositoryId}")
    @Operation(summary = "Remove a repository from a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.NO_CONTENT, description = HttpStatus.Description.NO_CONTENT),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,  description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,  description = HttpStatus.Description.NOT_FOUND)
    })
    public Response removeRepository(@PathParam("workspaceId") UUID workspaceId, @PathParam("repositoryId") UUID repositoryId) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Result<Void> result = sourceRepositoryCore.removeRepository(userId, workspaceId, repositoryId);
        if (!result.isSuccess()) return toResponse(result);
        return Response.noContent().build();
    }
}
