package com.backlogr.common;

import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.UUID;

public abstract class BaseController {

    @Inject
    protected JsonWebToken jwt;

    /** The authenticated user's id from the JWT subject claim. */
    protected UUID authenticatedUserId() {
        return UUID.fromString(jwt.getSubject());
    }

    protected <T> Response toResponse(Result<T> result) {
        if (result.isSuccess()) {
            return Response.status(result.getStatus()).entity(result.getValue()).build();
        }
        return Response.status(result.getStatus())
                .entity(new ErrorResponse(result.getStatus(), result.getMessage()))
                .build();
    }
}
