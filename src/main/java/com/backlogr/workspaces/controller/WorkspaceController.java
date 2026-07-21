package com.backlogr.workspaces.controller;

import com.backlogr.common.BaseController;
import com.backlogr.intelligence.core.RelevantFilesCore;
import com.backlogr.intelligence.domain.dto.RelevantFilesResponse;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.workspaces.core.WorkspaceCore;
import com.backlogr.tickets.domain.dto.TicketImportRequest;
import com.backlogr.tickets.domain.dto.UpdateTicketContextSourcesRequest;
import com.backlogr.workspaces.domain.dto.CreateWorkspaceRequest;
import com.backlogr.workspaces.domain.dto.InviteMemberRequest;
import com.backlogr.workspaces.domain.dto.WorkspaceMemberResponse;
import com.backlogr.workspaces.domain.dto.WorkspaceResponse;
import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;
import java.util.UUID;

@Path("/api/v1/workspaces")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Workspaces", description = "Workspace management operations")
@Authenticated
@SecurityRequirement(name = "jwt")
@RunOnVirtualThread
public class WorkspaceController extends BaseController {

    @Inject
    WorkspaceCore workspaceCore;

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContextCore ticketContextCore;

    @Inject
    RelevantFilesCore relevantFilesCore;


    @POST
    @Operation(summary = "Create a workspace", description = "Creates a workspace and automatically adds the owner as a member.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED, description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = WorkspaceResponse.class))),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,           description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,             description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,             description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY,  description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response createWorkspace(@Valid CreateWorkspaceRequest request) {
        UUID userId = authenticatedUserId();
        Result<WorkspaceResponse> result = workspaceCore.createWorkspace(userId, request);
        return toResponse(result);
    }

    @GET
    @Path("/{workspaceId}")
    @Operation(summary = "Get workspace details")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = WorkspaceResponse.class))),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getWorkspace(@PathParam("workspaceId") UUID workspaceId) {
        Result<WorkspaceResponse> result = workspaceCore.getWorkspace(workspaceId);
        return toResponse(result);
    }

    @GET
    @Path("/{workspaceId}/members")
    @Operation(summary = "List all members of a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = WorkspaceMemberResponse.class))),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getMembers(@PathParam("workspaceId") UUID workspaceId) {
        Result<List<WorkspaceMemberResponse>> result = workspaceCore.getMembers(workspaceId);
        return toResponse(result);
    }

    @POST
    @Path("/{workspaceId}/invite")
    @Operation(summary = "Invite a member to a workspace", description = "Only the workspace owner can invite members.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED, description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = WorkspaceMemberResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,  description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,  description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.CONFLICT,   description = HttpStatus.Description.CONFLICT)
    })
    public Response inviteMember(@PathParam("workspaceId") UUID workspaceId, @Valid InviteMemberRequest request) {
        UUID userId = authenticatedUserId();
        Result<WorkspaceMemberResponse> result = workspaceCore.inviteMember(userId, workspaceId, request);
        return toResponse(result);
    }

    @DELETE
    @Path("/{workspaceId}/members/{userId}")
    @Operation(summary = "Remove a member from a workspace", description = "Only the workspace owner can remove members. The owner cannot be removed.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.NO_CONTENT, description = HttpStatus.Description.NO_CONTENT),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST, description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,   description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,   description = HttpStatus.Description.NOT_FOUND)
    })
    public Response removeMember(@PathParam("workspaceId") UUID workspaceId, @PathParam("userId") UUID targetUserId) {
        UUID authenticatedUserId = authenticatedUserId();
        Result<Void> result = workspaceCore.removeMember(authenticatedUserId, workspaceId, targetUserId);
        if (!result.isSuccess()) return toResponse(result);
        return Response.noContent().build();
    }

    @POST
    @Path("/{workspaceId}/tickets/import")
    @Operation(summary = "Import a ticket into a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED,              description = HttpStatus.Description.CREATED),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,          description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,            description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,            description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.CONFLICT,             description = HttpStatus.Description.CONFLICT),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY, description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response importTicket(@PathParam("workspaceId") UUID workspaceId, @Valid TicketImportRequest request) {
        UUID userId = authenticatedUserId();
        return toResponse(ticketCore.importTicket(userId, workspaceId, request));
    }

    @GET
    @Path("/{workspaceId}/tickets")
    @Operation(summary = "List tickets in a workspace", description = "Use ?mine=true to return only tickets imported by the authenticated user.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK,        description = HttpStatus.Description.OK),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getTickets(
            @PathParam("workspaceId") UUID workspaceId,
            @QueryParam("mine") @DefaultValue("false") boolean mine) {
        UUID userId = authenticatedUserId();
        return toResponse(ticketCore.getTickets(userId, workspaceId, mine));
    }

    @GET
    @Path("/{workspaceId}/tickets/{ticketKey}")
    @Operation(summary = "Get a single ticket")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK,        description = HttpStatus.Description.OK),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getTicket(@PathParam("workspaceId") UUID workspaceId, @PathParam("ticketKey") String ticketKey) {
        UUID userId = authenticatedUserId();
        return toResponse(ticketCore.getTicket(userId, workspaceId, ticketKey));
    }

    @GET
    @Path("/{workspaceId}/tickets/{ticketKey}/comments")
    @Operation(summary = "Get comments for a ticket")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK,        description = HttpStatus.Description.OK),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getTicketComments(@PathParam("workspaceId") UUID workspaceId, @PathParam("ticketKey") String ticketKey) {
        UUID userId = authenticatedUserId();
        return toResponse(ticketCore.getTicketComments(userId, workspaceId, ticketKey));
    }

    @GET
    @Path("/{workspaceId}/tickets/{ticketKey}/context/sources")
    @Operation(summary = "List sources selected as ticket context")
    public Response getTicketContextSources(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("ticketKey") String ticketKey) {
        return toResponse(ticketContextCore.getSources(
                authenticatedUserId(), workspaceId, ticketKey));
    }

    @PUT
    @Path("/{workspaceId}/tickets/{ticketKey}/context/sources")
    @Operation(summary = "Replace the sources selected as ticket context")
    public Response replaceTicketContextSources(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("ticketKey") String ticketKey,
            @Valid UpdateTicketContextSourcesRequest request) {
        return toResponse(ticketContextCore.replaceSources(
                authenticatedUserId(), workspaceId, ticketKey, request));
    }

    @GET
    @Path("/{workspaceId}/tickets/{ticketKey}/context/relevant-files")
    @Operation(
            summary = "Get indexed files relevant to a ticket",
            description = "Returns grouped excerpts from the ticket's selected ready sources.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = RelevantFilesResponse.class))),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN, description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND, description = HttpStatus.Description.NOT_FOUND)
    })
    public Response getRelevantFiles(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("ticketKey") String ticketKey,
            @QueryParam("refresh") @DefaultValue("false") boolean refresh) {
        return toResponse(relevantFilesCore.getRelevantFiles(
                authenticatedUserId(), workspaceId, ticketKey, refresh));
    }

    @DELETE
    @Path("/{workspaceId}/tickets/{ticketKey}")
    @Operation(summary = "Remove a ticket from a workspace")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.NO_CONTENT, description = HttpStatus.Description.NO_CONTENT),
        @APIResponse(responseCode = HttpStatus.FORBIDDEN,  description = HttpStatus.Description.FORBIDDEN),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,  description = HttpStatus.Description.NOT_FOUND)
    })
    public Response deleteTicket(@PathParam("workspaceId") UUID workspaceId, @PathParam("ticketKey") String ticketKey) {
        UUID userId = authenticatedUserId();
        Result<Void> result = ticketCore.deleteTicket(userId, workspaceId, ticketKey);
        if (!result.isSuccess()) return toResponse(result);
        return Response.noContent().build();
    }
}
