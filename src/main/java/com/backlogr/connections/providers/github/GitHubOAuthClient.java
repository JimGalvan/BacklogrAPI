package com.backlogr.connections.providers.github;

import com.backlogr.connections.providers.github.dto.GitHubOAuthTokenResponse;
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
    GitHubOAuthTokenResponse exchange(
            @RestForm String client_id,
            @RestForm String client_secret,
            @RestForm String code);
}
