package com.backlogr.connections.controller;

import com.backlogr.common.Result;
import com.backlogr.common.BaseController;
import com.backlogr.connections.core.ConnectionWebhookService;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Path("/api/v1/webhooks")
@Consumes(MediaType.APPLICATION_JSON)
@RunOnVirtualThread
public class ConnectionWebhookController extends BaseController {
    @Inject ConnectionWebhookService service;

    @POST
    @Path("/{provider}")
    public Response receive(@PathParam("provider") String provider,
                            @Context HttpHeaders httpHeaders,
                            String payload) {
        Result<Void> result = service.handle(provider, lowerCasedHeaders(httpHeaders), payload);
        return result.isSuccess() ? Response.noContent().build() : toResponse(result);
    }

    private static Map<String, String> lowerCasedHeaders(HttpHeaders httpHeaders) {
        Map<String, String> headers = new LinkedHashMap<>();
        httpHeaders.getRequestHeaders().forEach((name, values) -> {
            if (!values.isEmpty()) headers.put(name.toLowerCase(Locale.ROOT), values.get(0));
        });
        return headers;
    }
}
