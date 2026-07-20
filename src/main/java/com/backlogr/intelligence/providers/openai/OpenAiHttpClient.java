package com.backlogr.intelligence.providers.openai;

import com.backlogr.intelligence.providers.openai.dto.OpenAiChatRequest;
import com.backlogr.intelligence.providers.openai.dto.OpenAiChatResponse;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = "openai-api")
@Path("/v1")
@Consumes(MediaType.APPLICATION_JSON)
public interface OpenAiHttpClient {

    @POST
    @Path("/chat/completions")
    @Produces(MediaType.APPLICATION_JSON)
    Uni<OpenAiChatResponse> chat(
            @HeaderParam("Authorization") String authorization,
            OpenAiChatRequest request);

    // Streaming responses arrive as Server-Sent Events. Each event's data payload is
    // one JSON chunk, terminated by the literal sentinel "[DONE]" — we deserialize
    // the payloads in OpenAiAiService.
    @POST
    @Path("/chat/completions")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    Multi<String> streamChat(
            @HeaderParam("Authorization") String authorization,
            OpenAiChatRequest request);
}
