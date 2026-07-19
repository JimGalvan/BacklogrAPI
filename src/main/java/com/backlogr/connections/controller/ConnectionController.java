package com.backlogr.connections.controller;

import com.backlogr.common.http.BaseController;
import com.backlogr.connections.core.ConnectionCore;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import java.util.UUID;

@Path("/api/v1/connections")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@SecurityRequirement(name = "jwt")
@Tag(name = "Connections", description = "Provider-neutral external connections")
@RunOnVirtualThread
public class ConnectionController extends BaseController {
    @Inject ConnectionCore connectionCore;
    @Inject JsonWebToken jwt;

    @GET
    @Operation(summary = "List the authenticated user's connections")
    public Response list() {
        return toResponse(connectionCore.list(userId()));
    }

    @GET
    @Path("/{connectionId}")
    public Response get(@PathParam("connectionId") UUID connectionId) {
        return toResponse(connectionCore.get(userId(), connectionId));
    }

    @GET
    @Path("/{connectionId}/targets")
    public Response listTargets(@PathParam("connectionId") UUID connectionId) {
        return toResponse(connectionCore.listTargets(userId(), connectionId));
    }

    @GET
    @Path("/{connectionId}/targets/{targetId}")
    public Response getTarget(@PathParam("connectionId") UUID connectionId,
                               @PathParam("targetId") UUID targetId) {
        return toResponse(connectionCore.getTarget(userId(), connectionId, targetId));
    }

    private UUID userId() {
        return UUID.fromString(jwt.getSubject());
    }
}
