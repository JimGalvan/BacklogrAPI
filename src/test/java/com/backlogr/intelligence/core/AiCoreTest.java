package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Provider;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.AiServiceFactory;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiCoreTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID WORKSPACE_ID = UUID.randomUUID();
    private static final String TICKET_KEY = "backlogr:demo#42";

    @Test
    void orchestratesAllThreeMvpOperationsWithDeterministicAi() throws Exception {
        StubAiService aiService = new StubAiService();
        AiCore core = core(Result.ok(githubIssue()), Optional.of(aiService));

        assertEquals(List.of("model-output"),
                core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY)
                        .collect().asList().await().indefinitely());
        assertEquals(List.of("model-output"),
                core.generateTestCases(USER_ID, WORKSPACE_ID, TICKET_KEY)
                        .collect().asList().await().indefinitely());
        assertEquals(List.of("model-output"),
                core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY)
                        .collect().asList().await().indefinitely());

        String tldrContext = userMessage(aiService.streamedPrompts.get(0));
        assertTrue(tldrContext.contains("Provider-neutral AI"));
        assertTrue(tldrContext.contains("id=9001"));
        assertTrue(tldrContext.contains("email=reviewer@example.com"));
        assertFalse(tldrContext.contains("Provider: GITHUB"));
        assertFalse(tldrContext.contains(TICKET_KEY));

        String testCaseContext = userMessage(aiService.streamedPrompts.get(1));
        assertTrue(testCaseContext.contains("Priority: HIGH"));
        assertTrue(testCaseContext.contains("Tags: mvp, ai"));

        assertEquals(1, aiService.askedPrompts.size());
        String reviewerContext = userMessage(aiService.streamedPrompts.get(2));
        assertTrue(reviewerContext.contains("First-pass findings to review"));
        assertTrue(reviewerContext.contains("SUMMARY: Ready for review"));
    }

    @Test
    void propagatesWorkspaceAuthorizationFailureBeforeCallingAi() {
        StubAiService aiService = new StubAiService();
        AiCore core = core(Result.forbidden("You are not a member of this workspace."), Optional.of(aiService));

        WebApplicationException exception = assertThrows(
                WebApplicationException.class,
                () -> core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY));

        assertEquals(403, exception.getResponse().getStatus());
        assertTrue(aiService.streamedPrompts.isEmpty());
    }

    @Test
    void reportsUnavailableAiServiceWithoutCallingAProvider() throws Exception {
        AiCore core = core(Result.ok(githubIssue()), Optional.empty());

        WebApplicationException exception = assertThrows(
                WebApplicationException.class,
                () -> core.generateTestCases(USER_ID, WORKSPACE_ID, TICKET_KEY));

        assertEquals(503, exception.getResponse().getStatus());
    }

    private AiCore core(Result<TicketWithComments> ticketResult, Optional<AiService> aiService) {
        AiCore core = new AiCore();
        core.ticketCore = new StubTicketCore(ticketResult);
        core.ticketContentFormatter = new TicketContentFormatter();
        core.aiServiceFactory = new StubAiServiceFactory(aiService);
        return core;
    }

    private TicketWithComments githubIssue() throws Exception {
        TicketAggregateResponse ticket = new TicketAggregateResponse(
                UUID.randomUUID(),
                TICKET_KEY,
                WORKSPACE_ID,
                USER_ID,
                "backlogr/demo",
                "Provider-neutral AI",
                Provider.GITHUB,
                document("Generate insights from the issue and comments."),
                TicketStatus.TODO,
                TicketPriority.HIGH,
                null,
                null,
                List.of("mvp", "ai"),
                Instant.parse("2026-07-19T12:00:00Z"),
                Instant.parse("2026-07-19T12:05:00Z"));
        TicketCommentResponse comment = new TicketCommentResponse(
                "9001",
                "reviewer@example.com",
                "reviewer",
                document("Keep the MVP ticket-only."),
                Instant.parse("2026-07-19T12:10:00Z"),
                Instant.parse("2026-07-19T12:10:00Z"));
        return new TicketWithComments(ticket, List.of(comment));
    }

    private JsonNode document(String text) throws Exception {
        return new ObjectMapper().readTree("""
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {"type": "paragraph", "content": [{"type": "text", "text": "%s"}]}
                  ]
                }
                """.formatted(text));
    }

    private String userMessage(Prompt prompt) {
        return prompt.messages().stream()
                .filter(message -> "user".equals(message.role()))
                .findFirst()
                .orElseThrow()
                .content();
    }

    private static final class StubTicketCore extends TicketCore {
        private final Result<TicketWithComments> result;

        private StubTicketCore(Result<TicketWithComments> result) {
            this.result = result;
        }

        @Override
        public Result<TicketWithComments> getTicketWithComments(
                UUID userId, UUID workspaceId, String ticketKey) {
            return result;
        }
    }

    private static final class StubAiServiceFactory extends AiServiceFactory {
        private final Optional<AiService> service;

        private StubAiServiceFactory(Optional<AiService> service) {
            this.service = service;
        }

        @Override
        public Optional<AiService> resolve(AiModelProvider provider) {
            return service;
        }
    }

    private static final class StubAiService implements AiService {
        private final List<Prompt> askedPrompts = new ArrayList<>();
        private final List<Prompt> streamedPrompts = new ArrayList<>();

        @Override
        public boolean supports(AiModelProvider provider) {
            return provider == AiModelProvider.GEMINI;
        }

        @Override
        public AiModelProvider getProvider() {
            return AiModelProvider.GEMINI;
        }

        @Override
        public String getModelName() {
            return "deterministic-test-model";
        }

        @Override
        public Uni<String> ask(Prompt prompt) {
            askedPrompts.add(prompt);
            return Uni.createFrom().item("SUMMARY: Ready for review");
        }

        @Override
        public Multi<String> stream(Prompt prompt) {
            streamedPrompts.add(prompt);
            return Multi.createFrom().item("model-output");
        }
    }
}
