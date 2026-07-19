package com.backlogr.connections.providers.github;

import com.backlogr.connections.providers.github.dto.*;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = "github-api")
@Produces(MediaType.APPLICATION_JSON)
public interface GitHubApiClient {
    @GET
    @Path("/user/installations")
    GitHubInstallationsResponse listUserInstallations(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @QueryParam("per_page") int perPage);

    @GET
    @Path("/app/installations/{installationId}")
    GitHubInstallation getInstallation(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("installationId") long installationId);

    @POST
    @Path("/app/installations/{installationId}/access_tokens")
    GitHubInstallationTokenResponse createInstallationToken(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("installationId") long installationId);

    @GET
    @Path("/installation/repositories")
    JsonNode listInstallationRepositories(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @QueryParam("per_page") int perPage);
}
