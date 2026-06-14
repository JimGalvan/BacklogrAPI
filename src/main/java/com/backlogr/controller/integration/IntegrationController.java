package com.backlogr.controller.integration;

import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import com.backlogr.controller.BaseController;
import com.backlogr.core.integration.IntegrationCore;
import com.backlogr.domain.dto.integration.ConnectIntegrationRequest;
import com.backlogr.domain.dto.integration.IntegrationResponse;
import com.backlogr.domain.enums.Provider;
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

@Path("/api/v1/integrations")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Integrations", description = "Connect external providers via personal access token")
@Authenticated
@SecurityRequirement(name = "jwt")
@RunOnVirtualThread
public class IntegrationController extends BaseController {

    @Inject
    IntegrationCore integrationCore;

    @Inject
    JsonWebToken jwt;

    @POST
    @Operation(
        summary = "Connect an external provider",
        description = "Stores a personal access token for the authenticated user and the given provider. Reconnecting replaces the stored token."
    )
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.CREATED, description = HttpStatus.Description.CREATED,
            content = @Content(schema = @Schema(implementation = IntegrationResponse.class))),
        @APIResponse(responseCode = HttpStatus.OK, description = "Existing integration updated",
            content = @Content(schema = @Schema(implementation = IntegrationResponse.class))),
        @APIResponse(responseCode = HttpStatus.BAD_REQUEST,          description = HttpStatus.Description.BAD_REQUEST),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,            description = HttpStatus.Description.NOT_FOUND),
        @APIResponse(responseCode = HttpStatus.UNPROCESSABLE_ENTITY, description = HttpStatus.Description.UNPROCESSABLE_ENTITY)
    })
    public Response connect(@Valid ConnectIntegrationRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Result<IntegrationResponse> result = integrationCore.connect(userId, request);
        return toResponse(result);
    }

    @GET
    @Operation(summary = "List the authenticated user's connected providers")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, description = HttpStatus.Description.OK,
            content = @Content(schema = @Schema(implementation = IntegrationResponse.class)))
    })
    public Response listIntegrations() {
        UUID userId = UUID.fromString(jwt.getSubject());
        return toResponse(integrationCore.listIntegrations(userId));
    }

    @DELETE
    @Path("/{provider}")
    @Operation(summary = "Disconnect an external provider", description = "Removes the stored token for the given provider.")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.NO_CONTENT, description = HttpStatus.Description.NO_CONTENT),
        @APIResponse(responseCode = HttpStatus.NOT_FOUND,  description = HttpStatus.Description.NOT_FOUND)
    })
    public Response disconnect(@PathParam("provider") Provider provider) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Result<Void> result = integrationCore.disconnect(userId, provider);
        if (!result.isSuccess()) return toResponse(result);
        return Response.noContent().build();
    }
}
