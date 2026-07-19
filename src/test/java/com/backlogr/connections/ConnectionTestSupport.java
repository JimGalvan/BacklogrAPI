package com.backlogr.connections;

import io.restassured.response.Response;

import java.util.UUID;

import static io.restassured.RestAssured.given;

final class ConnectionTestSupport {

    private ConnectionTestSupport() {
    }

    static Response register(String emailPrefix) {
        Response response = given().contentType("application/json")
                .body("{\"email\":\"" + emailPrefix + "-" + UUID.randomUUID()
                        + "@example.com\",\"password\":\"correct-horse-battery-staple\"}")
                .post("/api/v1/auth/register");
        response.then().statusCode(201);
        return response;
    }

    static String registerAndGetToken(String emailPrefix) {
        return register(emailPrefix).path("token");
    }
}
