package com.backlogr.connections;

import com.backlogr.common.Result;
import com.backlogr.connections.core.ConnectionCore;
import com.backlogr.connections.domain.dto.ConnectionTargetResponse;
import com.backlogr.connections.domain.dto.ConnectionResponse;
import com.backlogr.connections.domain.Connection;
import com.backlogr.accounts.domain.User;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.accounts.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ProviderConnectionTest {

    @Inject UserRepository userRepository;
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionCore connectionCore;
    @Inject ObjectMapper objectMapper;

    @Test
    void providerCatalogReportsMvpAvailabilityAndCapabilities() {
        given()
                .when().get("/api/v1/providers")
                .then()
                .statusCode(200)
                .body("size()", equalTo(4))
                .body("find { it.provider == 'GITHUB' }.availability", equalTo("AVAILABLE"))
                .body("find { it.provider == 'GITHUB' }.capabilities",
                        hasItems("WORK_ITEM_TRACKING", "SOURCE_CONTROL"))
                .body("find { it.provider == 'GITHUB' }.readOnly", equalTo(true))
                .body("find { it.provider == 'JIRA' }.availability", equalTo("COMING_SOON"))
                .body("find { it.provider == 'AZURE_DEVOPS' }.availability", equalTo("COMING_SOON"))
                .body("find { it.provider == 'FIGMA' }.availability", equalTo("COMING_SOON"));
    }

    @Test
    void legacyIntegrationEndpointsAreRemoved() {
        String token = registerAndGetToken();

        given()
                .auth().oauth2(token)
                .contentType("application/json")
                .body("{\"provider\":\"JIRA\",\"personalAccessToken\":\"must-not-be-stored\"}")
                .when().post("/api/v1/integrations")
                .then()
                .statusCode(404);

        given()
                .auth().oauth2(token)
                .contentType("application/json")
                .body("{\"provider\":\"GITHUB\",\"personalAccessToken\":\"must-not-be-stored\"}")
                .when().post("/api/v1/integrations")
                .then()
                .statusCode(404);
    }

    @Test
    @TestTransaction
    void connectionResponsesAreRedactedAndOwnershipIsEnforced() throws Exception {
        User owner = createUser();
        User attacker = createUser();
        Connection connection = createConnection(owner);

        Result<ConnectionResponse> ownerResult = connectionCore.get(owner.id, connection.id);
        assertTrue(ownerResult.isSuccess());
        String json = objectMapper.writeValueAsString(ownerResult.getValue());
        assertFalse(json.contains("access-secret"));
        assertFalse(json.contains("refresh-secret"));
        assertFalse(json.contains("providerMetadata"));

        assertEquals(404, connectionCore.get(attacker.id, connection.id).getStatus());
        assertEquals(404, connectionCore.listTargets(attacker.id, connection.id).getStatus());
    }

    @Test
    @TestTransaction
    void githubAllowsOnlyOneActiveContextPerUser() {
        User owner = createUser();
        Connection connection = createConnection(owner);

        Result<ConnectionTargetResponse> first = connectionCore.addTarget(
                owner.id, connection.id, "installation-1",
                ConnectionTargetType.ORGANIZATION, "Backlogr Demo");
        Result<ConnectionTargetResponse> duplicate = connectionCore.addTarget(
                owner.id, connection.id, "installation-2",
                ConnectionTargetType.PERSONAL_ACCOUNT, "Personal");

        assertEquals(201, first.getStatus());
        assertEquals(409, duplicate.getStatus());
    }

    @Test
    @TestTransaction
    void userCannotCreateDuplicateProviderConnections() {
        User owner = createUser();
        Result<ConnectionResponse> first = connectionCore.create(owner.id, Provider.GITHUB,
                AuthMethod.APP_INSTALLATION, "octocat", "first-secret");
        Result<ConnectionResponse> duplicate = connectionCore.create(owner.id, Provider.GITHUB,
                AuthMethod.APP_INSTALLATION, "octocat-2", "second-secret");
        assertEquals(201, first.getStatus());
        assertEquals(409, duplicate.getStatus());
    }

    private User createUser() {
        User user = new User();
        user.email = "connection-" + UUID.randomUUID() + "@example.com";
        user.passwordHash = BCrypt.hashpw("password", BCrypt.gensalt());
        userRepository.persist(user);
        userRepository.flush();
        return user;
    }

    private Connection createConnection(User owner) {
        Connection connection = connection(owner);
        connectionRepository.persist(connection);
        connectionRepository.flush();
        return connection;
    }

    private Connection connection(User owner) {
        Connection connection = new Connection();
        connection.user = owner;
        connection.provider = Provider.GITHUB;
        connection.authMethod = AuthMethod.APP_INSTALLATION;
        connection.status = ConnectionStatus.ACTIVE;
        connection.externalIdentity = "octocat";
        connection.accessCredential = "access-secret";
        connection.refreshCredential = "refresh-secret";
        connection.providerMetadata = "{\"private\":true}";
        return connection;
    }

    private String registerAndGetToken() {
        Response response = given().contentType("application/json")
                .body("{\"email\":\"provider-" + UUID.randomUUID()
                        + "@example.com\",\"password\":\"correct-horse-battery-staple\"}")
                .when().post("/api/v1/auth/register");
        response.then().statusCode(201);
        return response.path("token");
    }
}
