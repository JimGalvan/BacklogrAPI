package com.backlogr.connections;

import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderPolicy;
import com.backlogr.connections.providers.github.GitHubApiClient;
import com.backlogr.connections.providers.github.GitHubAppService;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@QuarkusTest
class GitHubAuthorizationTest {

    private static final StubCodeIntelligenceGateway CODE_INTELLIGENCE =
            new StubCodeIntelligenceGateway();

    @BeforeAll
    static void stubGitHubAuthorization() {
        QuarkusMock.installMockForType(new StubGitHubAppService(), GitHubAppService.class);
        QuarkusMock.installMockForType(CODE_INTELLIGENCE, CodeIntelligenceGateway.class);
    }

    @Test
    void authorizationCreatesGitHubInstallUrlAndStateIsSingleUse() {
        String token = ConnectionTestSupport.registerAndGetToken("github");

        Response begin = given().auth().oauth2(token).contentType("application/json")
                .body(Map.of("provider", "GITHUB", "returnPath", "//evil.example"))
                .post("/api/v1/connections/authorization");
        begin.then().statusCode(200)
                .body("provider", equalTo("GITHUB"))
                .body("url", startsWith("https://github.com/apps/backlogr-dev/installations/new?state="));

        String state = queryValue(begin.path("url"), "state");
        given().redirects().follow(false).queryParam("state", state)
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(303)
                .header("Location", allOf(
                        containsString("/integrations/callback"),
                        containsString("status=error"),
                        containsString("pending+approval")));

        given().redirects().follow(false).queryParam("state", state)
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(303)
                .header("Location", allOf(
                        containsString("status=error"),
                        containsString("already-used")));
    }

    @Test
    void successfulInstallationPersistsConnectionAndAdvancesOnboarding() {
        Response registration = ConnectionTestSupport.register("github-success");
        String token = registration.path("token");

        Response begin = given().auth().oauth2(token).contentType("application/json")
                .body(Map.of("provider", "GITHUB", "returnPath", "/onboarding"))
                .post("/api/v1/connections/authorization");
        String state = queryValue(begin.path("url"), "state");

        given().redirects().follow(false)
                .queryParam("state", state)
                .queryParam("code", "test-code")
                .queryParam("installation_id", "4242")
                .queryParam("setup_action", "install")
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(303)
                .header("Location", allOf(
                        containsString("/integrations/callback"),
                        containsString("provider=github"),
                        containsString("status=connected")));

        given().auth().oauth2(token)
                .get("/api/v1/connections")
                .then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].provider", equalTo("GITHUB"))
                .body("[0].authMethod", equalTo("APP_INSTALLATION"))
                .body("[0].status", equalTo("ACTIVE"))
                .body("[0].externalIdentity", equalTo("backlogr-demo"));

        given().auth().oauth2(token)
                .get("/api/v1/onboarding")
                .then().statusCode(200)
                .body("suggestedStep", equalTo("SOURCE"))
                .body("connection.displayName", equalTo("backlogr-demo"))
                .body("connection.status", equalTo("ACTIVE"))
                .body("source", nullValue());

        String workspaceId = registration.path("defaultWorkspace.id");
        given().auth().oauth2(token).contentType("application/json")
                .body(Map.of("url", "https://github.com/backlogr/demo-repository"))
                .post("/api/v1/workspaces/" + workspaceId + "/sources")
                .then().statusCode(201)
                .body("provider", equalTo("GITHUB"))
                .body("sourceType", equalTo("REPOSITORY"))
                .body("status", equalTo("PROFILING"))
                .body("indexJobId", notNullValue());

        assertEquals("GITHUB", CODE_INTELLIGENCE.lastRequest.provider());
        assertEquals("REPOSITORY", CODE_INTELLIGENCE.lastRequest.sourceType());
        assertEquals("temporary-installation-token", CODE_INTELLIGENCE.lastRequest.credential().value());

        given().auth().oauth2(token)
                .get("/api/v1/onboarding")
                .then().statusCode(200)
                .body("suggestedStep", equalTo("TICKET"))
                .body("source.displayName", equalTo("demo-repository"))
                .body("source.status", equalTo("PROFILING"));
    }

    @Test
    void importsGitHubIssueThroughWorkItemAdapter() {
        Response registration = ConnectionTestSupport.register("github-ticket-import");
        String token = registration.path("token");
        String workspaceId = registration.path("defaultWorkspace.id");

        Response begin = given().auth().oauth2(token).contentType("application/json")
                .body(Map.of("provider", "GITHUB", "returnPath", "/onboarding"))
                .post("/api/v1/connections/authorization");
        String state = queryValue(begin.path("url"), "state");
        given().redirects().follow(false)
                .queryParam("state", state)
                .queryParam("code", "test-code")
                .queryParam("installation_id", "4242")
                .queryParam("setup_action", "install")
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(303);

        String sourceId = given().auth().oauth2(token).contentType("application/json")
                .body(Map.of("url", "https://github.com/backlogr/demo-repository"))
                .post("/api/v1/workspaces/" + workspaceId + "/sources")
                .then().statusCode(201)
                .extract().path("id");

        Map<String, String> request = Map.of(
                "url", "https://github.com/Backlogr/Demo-Repository/issues/42");
        given().auth().oauth2(token).contentType("application/json")
                .body(request)
                .post("/api/v1/workspaces/" + workspaceId + "/tickets/import")
                .then().statusCode(201)
                .body("ticketKey", equalTo("backlogr:demo-repository#42"))
                .body("projectKey", equalTo("backlogr/demo-repository"))
                .body("provider", equalTo("GITHUB"))
                .body("externalUrl", equalTo("https://github.com/Backlogr/Demo-Repository/issues/42"))
                .body("title", equalTo("Provider-neutral onboarding"))
                .body("status", equalTo("TODO"))
                .body("assignee", equalTo("octocat"))
                .body("tags", hasSize(2))
                .body("media", hasSize(1))
                .body("media[0].id", equalTo("description-image-1"))
                .body("media[0].url", equalTo("https://github.com/user-attachments/assets/issue-image"))
                .body("media[0].origin", equalTo("DESCRIPTION"))
                .body("media[0].authorName", equalTo("reporter"))
                .body("description.format", equalTo("MARKDOWN"))
                .body("description.content", containsString("Imported from a **GitHub Issue**."));

        given().auth().oauth2(token).contentType("application/json")
                .body(request)
                .post("/api/v1/workspaces/" + workspaceId + "/tickets/import")
                .then().statusCode(409);

        String encodedTicketKey = "backlogr%3Ademo-repository%2342";
        given().auth().oauth2(token).urlEncodingEnabled(false)
                .get("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey)
                .then().statusCode(200)
                .body("ticketKey", equalTo("backlogr:demo-repository#42"));

        given().auth().oauth2(token).urlEncodingEnabled(false)
                .get("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey + "/comments")
                .then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].id", equalTo("9001"))
                .body("[0].authorName", equalTo("reviewer"))
                .body("[0].media", hasSize(1))
                .body("[0].media[0].id", equalTo("comment-9001-image-1"))
                .body("[0].media[0].url", equalTo("https://github.com/user-attachments/assets/comment-image.png"))
                .body("[0].media[0].mimeType", equalTo("image/png"))
                .body("[0].media[0].origin", equalTo("COMMENT"))
                .body("[0].media[0].commentId", equalTo("9001"))
                .body("[0].body.format", equalTo("MARKDOWN"))
                .body("[0].body.content", containsString("Keep the **Markdown** intact."));

        given().auth().oauth2(token).urlEncodingEnabled(false)
                .get("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey
                        + "/context/relevant-files")
                .then().statusCode(200)
                .body("grounding", equalTo("TICKET"))
                .body("files", hasSize(0))
                .body("warnings", hasSize(0));

        given().auth().oauth2(token).urlEncodingEnabled(false)
                .get("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey + "/context/sources")
                .then().statusCode(200)
                .body("$", hasSize(0));

        given().auth().oauth2(token).contentType("application/json").urlEncodingEnabled(false)
                .body(Map.of("sourceIds", List.of(sourceId)))
                .put("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey + "/context/sources")
                .then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].id", equalTo(sourceId));

        given().auth().oauth2(token).contentType("application/json").urlEncodingEnabled(false)
                .body(Map.of("sourceIds", List.of(UUID.randomUUID().toString())))
                .put("/api/v1/workspaces/" + workspaceId + "/tickets/" + encodedTicketKey + "/context/sources")
                .then().statusCode(400);
    }
    @Test
    void webhookRejectsInvalidSignature() {
        given().contentType("application/json")
                .header("X-GitHub-Event", "installation")
                .header("X-Hub-Signature-256", "sha256=invalid")
                .body(Map.of("action", "deleted", "installation", Map.of("id", 123)))
                .post("/api/v1/webhooks/github")
                .then().statusCode(401);
    }

    @Test
    void gitHubPolicyAllowsSingleActiveTargetForAccountLevelInstallations() {
        ProviderPolicy policy = Provider.GITHUB.getPolicy();
        assertEquals(1, policy.maxActiveTargets());
        assertEquals(Set.of(ConnectionTargetType.PERSONAL_ACCOUNT, ConnectionTargetType.ORGANIZATION),
                policy.supportedTargetTypes());
    }

    private static String queryValue(String url, String name) {
        String query = URI.create(url).getRawQuery();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name)) {
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            }
        }
        fail("Missing query parameter " + name);
        return null;
    }

    private static final class StubGitHubAppService extends GitHubAppService {
        @Override
        public GitHubApiClient.Installation authorize(String code, long installationId) {
            return new GitHubApiClient.Installation(
                    installationId,
                    new GitHubApiClient.Account(7L, "backlogr-demo", "User"),
                    "User",
                    Map.of("contents", "read", "issues", "read"),
                    "selected",
                    null
            );
        }

        @Override
        public GitHubApiClient.Issue getIssue(
                long installationId, String owner, String repository, long issueNumber) {
            return new GitHubApiClient.Issue(
                    420L,
                    issueNumber,
                    "Provider-neutral onboarding",
                    """
                            ### Description

                            Imported from a **GitHub Issue**.

                            <img width="711" alt="Issue screenshot" src="https://github.com/user-attachments/assets/issue-image" />
                            """,
                    "open",
                    Instant.parse("2026-07-19T12:00:00Z"),
                    Instant.parse("2026-07-19T12:30:00Z"),
                    new GitHubApiClient.Account(1L, "reporter", "User"),
                    new GitHubApiClient.Account(2L, "octocat", "User"),
                    List.of(new GitHubApiClient.Account(2L, "octocat", "User")),
                    List.of(new GitHubApiClient.Label("mvp"), new GitHubApiClient.Label("onboarding")),
                    null);
        }

        @Override
        public List<GitHubApiClient.IssueComment> getIssueComments(
                long installationId, String owner, String repository, long issueNumber) {
            return List.of(new GitHubApiClient.IssueComment(
                    9001L,
                    """
                            > Keep the **Markdown** intact.

                            ![Comment screenshot](https://github.com/user-attachments/assets/comment-image.png)
                            """,
                    new GitHubApiClient.Account(3L, "reviewer", "User"),
                    Instant.parse("2026-07-19T12:10:00Z"),
                    Instant.parse("2026-07-19T12:15:00Z")));
        }
        @Override
        public GitHubApiClient.Repository getRepository(
                long installationId, String owner, String repository) {
            return new GitHubApiClient.Repository(
                    99L,
                    repository,
                    "main",
                    "https://github.com/" + owner + "/" + repository + ".git",
                    "https://github.com/" + owner + "/" + repository
            );
        }

        @Override
        public GitHubApiClient.InstallationTokenResponse installationCredential(long installationId) {
            return new GitHubApiClient.InstallationTokenResponse(
                    "temporary-installation-token",
                    Instant.parse("2026-07-19T13:00:00Z"),
                    Map.of("contents", "read"));
        }
    }

    private static final class StubCodeIntelligenceGateway extends CodeIntelligenceGateway {
        CodeIntelligenceContracts.IndexRequest lastRequest;

        @Override
        public CodeIntelligenceContracts.IndexResponse index(CodeIntelligenceContracts.IndexRequest request) {
            lastRequest = request;
            return new CodeIntelligenceContracts.IndexResponse(
                    request.requestId(), request.requestId(), request.workspaceId(),
                    request.sourceId(), CodeIntelligenceContracts.IndexStatus.INDEXING, request.revision(), null);
        }

        @Override
        public CodeIntelligenceContracts.IndexResponse getIndexStatus(UUID jobId) {
            return new CodeIntelligenceContracts.IndexResponse(
                    jobId, jobId, lastRequest.workspaceId(), lastRequest.sourceId(),
                    CodeIntelligenceContracts.IndexStatus.READY, "resolved-commit-sha", null);
        }
    }
}
