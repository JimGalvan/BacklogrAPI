package com.backlogr.connections.providers.github;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RegisterRestClient(configKey = "github-api")
@Produces(MediaType.APPLICATION_JSON)
public interface GitHubApiClient {
    @GET
    @Path("/user/installations")
    InstallationsResponse listUserInstallations(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @QueryParam("per_page") int perPage);

    @GET
    @Path("/app/installations/{installationId}")
    Installation getInstallation(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("installationId") long installationId);

    @POST
    @Path("/app/installations/{installationId}/access_tokens")
    InstallationTokenResponse createInstallationToken(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("installationId") long installationId);

    @GET
    @Path("/installation/repositories")
    JsonNode listInstallationRepositories(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @QueryParam("per_page") int perPage);

    @GET
    @Path("/repos/{owner}/{repository}")
    Repository getRepository(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("owner") String owner,
            @PathParam("repository") String repository);

    @GET
    @Path("/repos/{owner}/{repository}/issues/{issueNumber}")
    Issue getIssue(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("owner") String owner,
            @PathParam("repository") String repository,
            @PathParam("issueNumber") long issueNumber);

    @GET
    @Path("/repos/{owner}/{repository}/issues/{issueNumber}/comments")
    List<IssueComment> listIssueComments(
            @HeaderParam("Authorization") String authorization,
            @HeaderParam("X-GitHub-Api-Version") String apiVersion,
            @PathParam("owner") String owner,
            @PathParam("repository") String repository,
            @PathParam("issueNumber") long issueNumber);

    record Account(long id, String login, String type) {}

    record Label(String name) {}

    record Issue(
            long id,
            long number,
            String title,
            String body,
            String state,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt,
            Account user,
            Account assignee,
            List<Account> assignees,
            List<Label> labels,
            @JsonProperty("pull_request") JsonNode pullRequest) {}

    record IssueComment(
            long id,
            String body,
            Account user,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt) {}

    record Repository(
            long id,
            String name,
            @JsonProperty("default_branch") String defaultBranch,
            @JsonProperty("clone_url") String cloneUrl,
            @JsonProperty("html_url") String htmlUrl) {}

    record Installation(
            long id,
            Account account,
            @JsonProperty("target_type") String targetType,
            Map<String, String> permissions,
            @JsonProperty("repository_selection") String repositorySelection,
            @JsonProperty("suspended_at") Instant suspendedAt) {}

    record InstallationsResponse(
            @JsonProperty("total_count") int totalCount,
            List<Installation> installations) {}

    record InstallationTokenResponse(
            String token,
            @JsonProperty("expires_at") Instant expiresAt,
            Map<String, String> permissions) {}
}
