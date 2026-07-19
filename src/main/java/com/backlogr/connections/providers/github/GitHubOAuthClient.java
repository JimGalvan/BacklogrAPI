package com.backlogr.connections.providers.github;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;
import org.jboss.resteasy.reactive.RestForm;

@Path("/login/oauth")
@RegisterRestClient(configKey = "github-oauth")
public interface GitHubOAuthClient {
    @POST
    @Path("/access_token")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Produces(MediaType.APPLICATION_JSON)
    TokenResponse exchange(
            @RestForm String client_id,
            @RestForm String client_secret,
            @RestForm String code);

    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            String tokenType,
            String scope,
            String error,
            @JsonProperty("error_description") String errorDescription) {}
}
