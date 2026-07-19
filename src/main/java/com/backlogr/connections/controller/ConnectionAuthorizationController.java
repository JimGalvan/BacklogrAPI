package com.backlogr.connections.controller;

import com.backlogr.common.Result;
import com.backlogr.common.BaseController;
import com.backlogr.connections.core.GitHubConnectionService;
import com.backlogr.connections.domain.dto.*;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import org.eclipse.microprofile.jwt.JsonWebToken;
import java.util.UUID;

@Path("/api/v1/connections")
@Produces(MediaType.APPLICATION_JSON)
@RunOnVirtualThread
public class ConnectionAuthorizationController extends BaseController {
    @Inject GitHubConnectionService service;
    @Inject JsonWebToken jwt;

    @POST
    @Path("/authorization")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    public Response begin(@Valid AuthorizationRequest request) {
        return toResponse(service.begin(UUID.fromString(jwt.getSubject()), request));
    }

    @GET
    @Path("/authorization/callback")
    public Response callback(@QueryParam("state") String state,
                             @QueryParam("code") String code,
                             @QueryParam("installation_id") String installationId,
                             @QueryParam("setup_action") String setupAction,
                             @QueryParam("error") String error) {
        return toResponse(service.complete(state, code, installationId, setupAction, error));
    }

    @POST
    @Path("/{connectionId}/test")
    @Authenticated
    public Response test(@PathParam("connectionId") UUID connectionId) {
        return toResponse(service.test(UUID.fromString(jwt.getSubject()), connectionId));
    }

    @DELETE
    @Path("/{connectionId}")
    @Authenticated
    public Response disconnect(@PathParam("connectionId") UUID connectionId) {
        Result<Void> result = service.disconnect(UUID.fromString(jwt.getSubject()), connectionId);
        return result.isSuccess() ? Response.noContent().build() : toResponse(result);
    }
}
