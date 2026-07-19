package com.backlogr.connections.controller;

import com.backlogr.connections.core.ProviderCore;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/v1/providers")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Providers", description = "External provider availability and capabilities")
@RunOnVirtualThread
public class ProviderController {

    @Inject
    ProviderCore providerCore;

    @GET
    @Operation(summary = "List provider availability")
    public Response list() {
        return Response.ok(providerCore.list()).build();
    }
}
