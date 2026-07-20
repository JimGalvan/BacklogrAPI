package com.backlogr.intelligence;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class AiControllerTest {

    @Test
    void aiEndpointsRequireAuthentication() {
        given()
                .get("/api/v1/workspaces/" + UUID.randomUUID()
                        + "/ai/tickets/backlogr%3Ademo%2342/tldr")
                .then()
                .statusCode(401);
    }

    @Test
    void authenticatedRequestDecodesGitHubTicketKey() {
        Response registration = register("ai-route");
        String token = registration.path("token");
        String workspaceId = registration.path("defaultWorkspace.id");

        given()
                .urlEncodingEnabled(false)
                .auth().oauth2(token)
                .get("/api/v1/workspaces/" + workspaceId
                        + "/ai/tickets/backlogr%3Ademo%2342/tldr")
                .then()
                .statusCode(404)
                .body("message", equalTo("Requested resource not found."));
    }

    @Test
    void workspaceMembershipIsEnforced() {
        Response member = register("ai-member");
        Response otherWorkspace = register("ai-other");

        given()
                .urlEncodingEnabled(false)
                .auth().oauth2(member.path("token"))
                .get("/api/v1/workspaces/" + otherWorkspace.path("defaultWorkspace.id")
                        + "/ai/tickets/backlogr%3Ademo%2342/refinement")
                .then()
                .statusCode(403)
                .body("message", equalTo("Authenticated but not authorised to perform this action."));
    }

    private Response register(String prefix) {
        return given()
                .contentType("application/json")
                .body("{\"email\":\"" + prefix + "-" + UUID.randomUUID()
                        + "@example.com\",\"password\":\"correct-horse-battery-staple\"}")
                .post("/api/v1/auth/register")
                .then()
                .statusCode(201)
                .extract().response();
    }
}
