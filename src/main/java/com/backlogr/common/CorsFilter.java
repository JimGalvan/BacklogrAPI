package com.backlogr.common;

import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Optional;

@Provider
@PreMatching
public class CorsFilter implements ContainerRequestFilter {

    @Inject
    RoutingContext routingContext;

    /**
     * Origins allowed to call the API. When unset, any origin is echoed back —
     * convenient for local development, but set CORS_ORIGINS to the frontend URL
     * in deployed environments.
     */
    @ConfigProperty(name = "cors.allowed-origins")
    Optional<List<String>> allowedOrigins;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        String origin = routingContext.request().getHeader("Origin");

        if (origin != null && isAllowed(origin)) {
            // Set headers at the Vert.x layer so they are present for all response
            // types — including SSE streams where the JAX-RS response filter fires
            // too late (after headers are already flushed).
            routingContext.response().putHeader("Access-Control-Allow-Origin",      origin);
            routingContext.response().putHeader("Access-Control-Allow-Methods",     "GET,POST,PUT,PATCH,DELETE,OPTIONS");
            routingContext.response().putHeader("Access-Control-Allow-Headers",     "Content-Type,Authorization");
            routingContext.response().putHeader("Access-Control-Allow-Credentials", "true");
            routingContext.response().putHeader("Access-Control-Max-Age",           "86400");
            routingContext.response().putHeader("Vary",                             "Origin");
        }

        if ("OPTIONS".equalsIgnoreCase(requestContext.getMethod())) {
            requestContext.abortWith(Response.ok().build());
        }
    }

    private boolean isAllowed(String origin) {
        List<String> origins = allowedOrigins.orElse(List.of());
        if (origins.isEmpty()) return true;
        return origins.stream().anyMatch(allowed -> allowed.trim().equals(origin));
    }
}
