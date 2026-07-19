package com.backlogr.connections.controller;

import com.backlogr.common.Result;
import com.backlogr.common.BaseController;
import com.backlogr.connections.core.ConnectionWebhookService;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

@Path("/api/v1/webhooks")
@Consumes(MediaType.APPLICATION_JSON)
@RunOnVirtualThread
public class ConnectionWebhookController extends BaseController {
    @Inject ConnectionWebhookService service;

    @POST
    @Path("/{provider}")
    public Response receive(@PathParam("provider") String provider,
                            @HeaderParam("X-GitHub-Event") String event,
                            @HeaderParam("X-Hub-Signature-256") String signature,
                            String payload) {
        Result<Void> result = service.handle(provider, event, signature, payload);
        return result.isSuccess() ? Response.noContent().build() : toResponse(result);
    }
}
