package com.backlogr.onboarding;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class RegistrationOnboardingTest {

    @Test
    void registrationCreatesSessionWorkspaceAndInitialOnboardingState() {
        String email = uniqueEmail();
        Response registration = register(email);
        String token = registration.path("token");
        String userId = registration.path("user.id");

        registration.then()
                .statusCode(201)
                .body("user.email", equalTo(email))
                .body("token", not(blankOrNullString()))
                .body("refreshToken", not(blankOrNullString()))
                .body("defaultWorkspace.name", equalTo("My Workspace"))
                .body("defaultWorkspace.ownerId", equalTo(userId));

        given()
                .auth().oauth2(token)
                .when().get("/api/v1/onboarding")
                .then()
                .statusCode(200)
                .body("completed", equalTo(false))
                .body("suggestedStep", equalTo("CONNECT"))
                .body("defaultWorkspace.ownerId", equalTo(userId))
                .body("connection", equalTo(null))
                .body("source", equalTo(null))
                .body("ticket", equalTo(null));

        given()
                .auth().oauth2(token)
                .when().get("/api/v1/users/" + userId + "/workspaces")
                .then()
                .statusCode(200)
                .body("$", hasSize(1));
    }

    @Test
    void onboardingCompletionIsPersistedAndIdempotent() {
        Response registration = register(uniqueEmail());
        String token = registration.path("token");

        for (int i = 0; i < 2; i++) {
            given()
                    .auth().oauth2(token)
                    .when().post("/api/v1/onboarding/complete")
                    .then()
                    .statusCode(200)
                    .body("completed", equalTo(true))
                    .body("suggestedStep", equalTo("DONE"));
        }

        given()
                .auth().oauth2(token)
                .when().get("/api/v1/onboarding")
                .then()
                .statusCode(200)
                .body("completed", equalTo(true))
                .body("suggestedStep", equalTo("DONE"));
    }

    @Test
    void duplicateRegistrationDoesNotCreateAnotherWorkspace() {
        String email = uniqueEmail();
        Response first = register(email);
        String token = first.path("token");
        String userId = first.path("user.id");

        register(email).then().statusCode(409);

        given().auth().oauth2(token)
                .when().get("/api/v1/users/" + userId + "/workspaces")
                .then().statusCode(200).body("$", hasSize(1));
    }

    private Response register(String email) {
        return given()
                .contentType("application/json")
                .body("{\"email\":\"" + email + "\",\"password\":\"correct-horse-battery-staple\"}")
                .when().post("/api/v1/auth/register");
    }

    private String uniqueEmail() {
        return "ticket1-" + UUID.randomUUID() + "@example.com";
    }
}
