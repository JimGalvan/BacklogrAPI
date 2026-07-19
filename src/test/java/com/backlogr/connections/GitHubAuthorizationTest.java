package com.backlogr.connections;

import com.backlogr.connections.core.ConnectionCore;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.Provider;
import io.quarkus.test.junit.QuarkusTest;
import com.backlogr.connections.providers.github.GitHubAppService;
import com.backlogr.connections.providers.github.dto.GitHubAccount;
import com.backlogr.connections.providers.github.dto.GitHubInstallation;
import io.quarkus.test.junit.QuarkusMock;
import org.junit.jupiter.api.BeforeAll;
import java.util.Map;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.util.UUID;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class GitHubAuthorizationTest {
    @Inject ConnectionCore connectionCore;

    @Test
    void authorizationCreatesGitHubInstallUrlAndStateIsSingleUse() {
        Response registration = register();
        String token = registration.path("token");

        Response begin = given().auth().oauth2(token).contentType("application/json")
                .body("{\"provider\":\"GITHUB\",\"returnPath\":\"//evil.example\"}")
                .post("/api/v1/connections/authorization");
        begin.then().statusCode(200)
                .body("provider", equalTo("GITHUB"))
                .body("url", startsWith("https://github.com/apps/backlogr/installations/new?state="));

        String state = queryValue(begin.path("url"), "state");
        given().queryParam("state", state)
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(422)
                .body("message", containsString("pending approval"));

        given().queryParam("state", state)
                .get("/api/v1/connections/authorization/callback")
                .then().statusCode(400)
                .body("message", containsString("already-used"));
    }

    @Test
    void disconnectRemovesOwnedConnection() {
        Response registration = register();
        String token = registration.path("token");
        UUID userId = UUID.fromString(registration.path("user.id"));
        UUID connectionId = connectionCore.create(userId, Provider.GITHUB,
                AuthMethod.APP_INSTALLATION, "octocat", "installation:123").getValue().id();

        given().auth().oauth2(token)
                .delete("/api/v1/connections/" + connectionId)
                .then().statusCode(204);

        given().auth().oauth2(token)
                .get("/api/v1/connections/" + connectionId)
                .then().statusCode(404);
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

    private static Response register() {
        Response response = given().contentType("application/json")
                .body("{\"email\":\"github-" + UUID.randomUUID()
                        + "@example.com\",\"password\":\"correct-horse-battery-staple\"}")
                .post("/api/v1/auth/register");
        response.then().statusCode(201);
        return response;
    }

    private static String queryValue(String url, String name) {
        String query = URI.create(url).getRawQuery();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name)) return java.net.URLDecoder.decode(parts[1], java.nio.charset.StandardCharsets.UTF_8);
        }
        fail("Missing query parameter " + name);
        return null;
    }
}
