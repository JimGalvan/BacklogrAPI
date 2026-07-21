package com.backlogr.intelligence.controller;

import com.backlogr.common.BaseController;
import com.backlogr.intelligence.core.AiCore;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

import static com.backlogr.common.HttpStatus.Description;
import static com.backlogr.common.HttpStatus.FORBIDDEN;
import static com.backlogr.common.HttpStatus.NOT_FOUND;
import static com.backlogr.common.HttpStatus.OK;

@Path("/api/v1/workspaces/{workspaceId}/ai")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "AI", description = "AI-powered ticket insights")
@Authenticated
@SecurityRequirement(name = "jwt")
public class AiController extends BaseController {

    @Inject
    AiCore aiCore;

    @GET
    @Path("/tickets/{ticketKey}/refinement")
    @Blocking
    @Operation(
            summary     = "Generate refinement findings for a ticket",
            description = "Returns up to five evidence-backed decisions using the ticket and its explicitly selected source context."
    )
    @APIResponses({
            @APIResponse(responseCode = OK,        description = Description.OK),
            @APIResponse(responseCode = FORBIDDEN,  description = Description.FORBIDDEN),
            @APIResponse(responseCode = NOT_FOUND,  description = Description.NOT_FOUND)
    })
    public RefinementFindingsResponse runRefinementAnalysis(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("ticketKey")   String ticketKey,
            @QueryParam("refresh") @DefaultValue("false") boolean refresh) {
        UUID userId = authenticatedUserId();
        return aiCore.runRefinementAnalysis(userId, workspaceId, ticketKey, refresh);
    }

    @GET
    @Path("/tickets/{ticketKey}/tldr")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @Blocking
    @Operation(
            summary     = "Generate a TL;DR for a ticket",
            description = "Streams a concise 2-3 sentence summary of the ticket using the configured AI model. Tokens are emitted as Server-Sent Events."
    )
    @APIResponses({
            @APIResponse(responseCode = OK,        description = Description.OK),
            @APIResponse(responseCode = FORBIDDEN,  description = Description.FORBIDDEN),
            @APIResponse(responseCode = NOT_FOUND,  description = Description.NOT_FOUND)
    })
    public Multi<String> getTlDr(
            @PathParam("workspaceId") UUID workspaceId,
            @PathParam("ticketKey")   String ticketKey,
            @QueryParam("refresh") @DefaultValue("false") boolean refresh) {
        UUID userId = authenticatedUserId();
        return aiCore.getTlDr(userId, workspaceId, ticketKey, refresh);
    }
}
