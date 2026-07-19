package com.backlogr.controller.onboarding;

import com.backlogr.common.HttpStatus;
import com.backlogr.common.Result;
import com.backlogr.controller.BaseController;
import com.backlogr.core.onboarding.OnboardingCore;
import com.backlogr.domain.dto.onboarding.OnboardingResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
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

@Path("/api/v1/onboarding")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@SecurityRequirement(name = "jwt")
@Tag(name = "Onboarding", description = "Provider-neutral onboarding state")
@RunOnVirtualThread
public class OnboardingController extends BaseController {

    @Inject
    OnboardingCore onboardingCore;

    @Inject
    JsonWebToken jwt;

    @GET
    @Operation(summary = "Get onboarding state")
    @APIResponses({
        @APIResponse(responseCode = HttpStatus.OK, content = @Content(schema = @Schema(implementation = OnboardingResponse.class))),
        @APIResponse(responseCode = HttpStatus.UNAUTHORIZED, description = HttpStatus.Description.UNAUTHORIZED)
    })
    public Response getStatus() {
        Result<OnboardingResponse> result = onboardingCore.getStatus(UUID.fromString(jwt.getSubject()));
        return toResponse(result);
    }

    @POST
    @Path("/complete")
    @Operation(summary = "Complete onboarding")
    public Response complete() {
        Result<OnboardingResponse> result = onboardingCore.complete(UUID.fromString(jwt.getSubject()));
        return toResponse(result);
    }
}
