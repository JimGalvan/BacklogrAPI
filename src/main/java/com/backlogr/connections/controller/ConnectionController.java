package com.backlogr.connections.controller;

import com.backlogr.common.BaseController;
import com.backlogr.common.Result;
import com.backlogr.connections.core.ConnectionAuthorizationCore;
import com.backlogr.connections.core.ConnectionCore;
import com.backlogr.connections.domain.dto.AuthorizationRequest;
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
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Path("/api/v1/connections")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Connections", description = "Provider-neutral external connections")
@RunOnVirtualThread
public class ConnectionController extends BaseController {

    @Inject ConnectionCore connectionCore;
    @Inject ConnectionAuthorizationCore authorizationCore;
    @Inject JsonWebToken jwt;
    @ConfigProperty(name = "frontend.url") URI frontendUrl;

    // --- Read ---

    @GET
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "List the authenticated user's connections")
    public Response list() {
        return toResponse(connectionCore.list(userId()));
    }

    @GET
    @Path("/{connectionId}")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    public Response get(@PathParam("connectionId") UUID connectionId) {
        return toResponse(connectionCore.get(userId(), connectionId));
    }

    @GET
    @Path("/{connectionId}/targets")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    public Response listTargets(@PathParam("connectionId") UUID connectionId) {
        return toResponse(connectionCore.listTargets(userId(), connectionId));
    }

    @GET
    @Path("/{connectionId}/targets/{targetId}")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    public Response getTarget(@PathParam("connectionId") UUID connectionId,
                              @PathParam("targetId") UUID targetId) {
        return toResponse(connectionCore.getTarget(userId(), connectionId, targetId));
    }

    // --- Lifecycle ---

    @POST
    @Path("/authorization")
    @Consumes(MediaType.APPLICATION_JSON)
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Begin the authorization flow for a provider")
    public Response begin(@Valid AuthorizationRequest request) {
        return toResponse(authorizationCore.begin(userId(), request));
    }

    @POST
    @Path("/{connectionId}/test")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Test that a connection's credentials are still valid")
    public Response test(@PathParam("connectionId") UUID connectionId) {
        return toResponse(authorizationCore.test(userId(), connectionId));
    }

    @DELETE
    @Path("/{connectionId}")
    @Authenticated
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Disconnect and remove a connection")
    public Response disconnect(@PathParam("connectionId") UUID connectionId) {
        Result<Void> result = authorizationCore.disconnect(userId(), connectionId);
        return result.isSuccess() ? Response.noContent().build() : toResponse(result);
    }

    // --- Provider redirect (public: the user's browser arrives here from the provider) ---

    @GET
    @Path("/authorization/callback")
    @Operation(summary = "Shared authorization callback every provider redirects the user back to")
    public Response callback(@QueryParam("state") String state, @Context UriInfo uriInfo) {
        Map<String, String> callbackParameters = new LinkedHashMap<>();
        uriInfo.getQueryParameters().forEach((name, values) -> {
            if (!values.isEmpty()) callbackParameters.put(name, values.get(0));
        });
        ConnectionAuthorizationCore.CallbackOutcome outcome =
                authorizationCore.complete(state, callbackParameters);
        Result<?> result = outcome.result();
        String provider = outcome.provider() == null
                ? "github" : outcome.provider().name().toLowerCase(Locale.ROOT);
        URI callback = UriBuilder.fromUri(frontendUrl)
                .path("integrations/callback")
                .queryParam("provider", provider)
                .queryParam("status", result.isSuccess() ? "connected" : "error")
                .queryParam("returnPath", result.isSuccess()
                        ? outcome.result().getValue().returnPath() : "/onboarding")
                .queryParam("message", result.isSuccess() ? "" : result.getMessage())
                .build();
        return Response.seeOther(callback).build();
    }

    private UUID userId() {
        return UUID.fromString(jwt.getSubject());
    }
}
