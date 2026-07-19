package com.backlogr.sources.providers.azure;

import com.backlogr.sources.providers.azure.AzureRepositoryResponse;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Azure DevOps Git REST API. Base URL (https://dev.azure.com) is configured via
 * {@code quarkus.rest-client.azure-devops.url}; the organization is the first path segment.
 */
@RegisterRestClient(configKey = "azure-devops")
@Produces(MediaType.APPLICATION_JSON)
public interface AzureDevOpsClient {

    @GET
    @Path("/{organization}/{project}/_apis/git/repositories/{repository}")
    AzureRepositoryResponse getRepository(
        @PathParam("organization") String organization,
        @PathParam("project") String project,
        @PathParam("repository") String repository,
        @QueryParam("api-version") String apiVersion,
        @HeaderParam("Authorization") String authorization
    );
}
