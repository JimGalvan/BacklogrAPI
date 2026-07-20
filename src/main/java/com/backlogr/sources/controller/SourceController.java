package com.backlogr.sources.controller;

import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import com.backlogr.common.BaseController;
import com.backlogr.sources.core.SourceCore;
import com.backlogr.sources.domain.dto.AddSourceRequest;
import com.backlogr.sources.domain.dto.SourceResponse;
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
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

@Path("/api/v1/workspaces/{workspaceId}/sources")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Sources", description = "Connect external sources (code repositories, design projects, ...) to a workspace")
@Authenticated
@SecurityRequirement(name = "jwt")
@RunOnVirtualThread
public class SourceController extends BaseController {

    @Inject
    SourceCore sourceCore;


    @POST
    @Operation(
        summary = "Add a source to a workspace",
        description = "The provider is inferred from the URL host and matched to the user's connection. The source is fetched and stored with status CONNECTED; profiling is a separate action."
    )
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED, description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = SourceResponse.class))),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,          description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,            description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,            description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.CONFLICT,             description = HttpStatus.Description.CONFLICT),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY, description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response addSource(@PathParam("workspaceId") UUID workspaceId, @Valid AddSourceRequest request) {
        UUID userId = authenticatedUserId();
        Result<SourceResponse> result = sourceCore.addSource(userId, workspaceId, request);
        return toResponse(result);
    }

    @GET
    @Operation(summary = "List sources connected to a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = SourceResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response listSources(@PathParam("workspaceId") UUID workspaceId) {
        UUID userId = authenticatedUserId();
        return toResponse(sourceCore.listSources(userId, workspaceId));
    }

    @GET
    @Path("/{sourceId}")
    @Operation(summary = "Get a single source")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = SourceResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getSource(@PathParam("workspaceId") UUID workspaceId, @PathParam("sourceId") UUID sourceId) {
        UUID userId = authenticatedUserId();
        return toResponse(sourceCore.getSource(userId, workspaceId, sourceId));
    }

    @POST
    @Path("/{sourceId}/reindex")
    @Operation(summary = "Reindex a repository source")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = SourceResponse.class))),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST, description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response reindexSource(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("sourceId") UUID sourceId) {
        return toResponse(sourceCore.reindexSource(authenticatedUserId(), workspaceId, sourceId));
    }

    @DELETE
    @Path("/{sourceId}")
    @Operation(summary = "Remove a source from a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.NO_CONTENT, description = HttpStatus.Description.NO_CONTENT),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,  description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,  description = HttpStatus.Description.NOT_FOUND)
    })
    public Response removeSource(@PathParam("workspaceId") UUID workspaceId, @PathParam("sourceId") UUID sourceId) {
        UUID userId = authenticatedUserId();
        Result<Void> result = sourceCore.removeSource(userId, workspaceId, sourceId);
        if (!result.isSuccess()) return toResponse(result);
        return Response.noContent().build();
    }
}
