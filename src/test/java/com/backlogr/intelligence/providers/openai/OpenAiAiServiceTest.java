package com.backlogr.intelligence.providers.openai;

import com.backlogr.intelligence.domain.AiContentPart;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.providers.openai.dto.OpenAiChatRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import io.smallrye.mutiny.Multi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpenAiAiServiceTest {

    private OpenAiAiService service;

    @BeforeEach
    void setUp() {
        service = new OpenAiAiService();
        service.objectMapper = new ObjectMapper();
    }

    @Test
    void contentDeltaYieldsItsText() {
        assertEquals("Hello", service.parseToken(
                "{\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}"));
    }

    @Test
    void chunksWithoutTextYieldEmptyStringRatherThanNull() {
        // Mutiny's map() throws NullPointerException on a null item, which would kill
        // the SSE stream mid-response — every one of these must return "".
        assertEquals("", service.parseToken("[DONE]"));
        assertEquals("", service.parseToken("{\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}"));
        assertEquals("", service.parseToken("{\"choices\":[]}"));
        assertEquals("", service.parseToken("{\"choices\":[{\"finish_reason\":\"stop\"}]}"));
        assertEquals("", service.parseToken("not json"));
        assertEquals("", service.parseToken(""));
        assertEquals("", service.parseToken(null));
    }

    @Test
    void streamPipelineSurvivesAFullResponseSequence() {
        List<String> events = List.of(
                "{\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":\"\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"Refinement\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\" ready\"}}]}",
                "{\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}",
                "[DONE]");

        List<String> tokens = Multi.createFrom().iterable(events)
                .map(service::parseToken)
                .filter(token -> !token.isEmpty())
                .collect().asList()
                .await().indefinitely();

        assertEquals(List.of("Refinement", " ready"), tokens);
    }

    @Test
    void keepsTextOnlyMessagesInTheLegacyOpenAiShape() {
        service.defaultModel = "gpt-test";
        service.reasoningEffort = "low";

        OpenAiChatRequest request = service.buildRequest(
                Prompt.builder().system("System instructions").user("Ticket context").build(), false);
        JsonNode json = service.objectMapper.valueToTree(request);

        assertEquals("System instructions", json.at("/messages/0/content").asText());
        assertEquals("Ticket context", json.at("/messages/1/content").asText());
        assertEquals(false, json.get("stream").asBoolean());
    }

    @Test
    void mapsOrderedTextAndImagePartsToOpenAiContent() {
        service.defaultModel = "gpt-test";
        service.reasoningEffort = "low";
        Prompt prompt = Prompt.builder()
                .system("Analyze the ticket")
                .user(List.of(
                        AiContentPart.text("Screenshot 1 — ticket description"),
                        AiContentPart.image("https://example.com/screenshot.png", AiContentPart.ImageDetail.HIGH),
                        AiContentPart.text("Screenshot 2 — comment 9001"),
                        AiContentPart.image("https://example.com/comment.png", AiContentPart.ImageDetail.LOW)))
                .build();

        JsonNode json = service.objectMapper.valueToTree(service.buildRequest(prompt, true));

        assertEquals("Analyze the ticket", json.at("/messages/0/content").asText());
        assertEquals("text", json.at("/messages/1/content/0/type").asText());
        assertEquals("Screenshot 1 — ticket description", json.at("/messages/1/content/0/text").asText());
        assertEquals("image_url", json.at("/messages/1/content/1/type").asText());
        assertEquals("https://example.com/screenshot.png",
                json.at("/messages/1/content/1/image_url/url").asText());
        assertEquals("high", json.at("/messages/1/content/1/image_url/detail").asText());
        assertEquals("Screenshot 2 — comment 9001", json.at("/messages/1/content/2/text").asText());
        assertEquals("low", json.at("/messages/1/content/3/image_url/detail").asText());
        assertEquals(true, json.get("stream").asBoolean());
    }
}
