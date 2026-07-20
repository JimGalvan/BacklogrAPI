package com.backlogr.intelligence.providers.openai;

import com.fasterxml.jackson.databind.ObjectMapper;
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
}
