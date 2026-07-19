package com.backlogr.connections;

import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderPolicy;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

@QuarkusTest
class GitHubAuthorizationTest {

    @Test
    void authorizationCreatesGitHubInstallUrlAndStateIsSingleUse() {
        String token = ConnectionTestSupport.registerAndGetToken("github");

        Response begin = given().auth().oauth2(token).contentType("application/json")
                .body("{\"provider\":\"GITHUB\",\"returnPath\":\"//evil.example\"}")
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
    void webhookRejectsInvalidSignature() {
        given().contentType("application/json")
                .header("X-GitHub-Event", "installation")
                .header("X-Hub-Signature-256", "sha256=invalid")
                .body("{\"action\":\"deleted\",\"installation\":{\"id\":123}}")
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
}
