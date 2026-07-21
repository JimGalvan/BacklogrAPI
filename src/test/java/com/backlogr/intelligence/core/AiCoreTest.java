package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Provider;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.intelligence.cache.InsightCache;
import com.backlogr.intelligence.cache.InsightCacheKeyFactory;
import com.backlogr.intelligence.domain.AiContentPart;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.SystemPromptConstants;
import com.backlogr.intelligence.domain.dto.RefinementFindingsResponse;
import com.backlogr.intelligence.observability.AiTelemetry;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.AiServiceFactory;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketMediaOrigin;
import com.backlogr.tickets.domain.TicketMediaType;
import com.backlogr.tickets.domain.TicketStatus;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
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
    void orchestratesBothMvpAiOperationsWithDeterministicAi() throws Exception {
        StubAiService aiService = new StubAiService();
        AiCore core = core(Result.ok(githubIssue()), Optional.of(aiService));

        assertEquals(List.of("model-output"),
                core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY)
                        .collect().asList().await().indefinitely());
        RefinementFindingsResponse findings =
                core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY);
        assertEquals(RefinementFindingsResponse.Grounding.TICKET, findings.grounding());
        assertEquals(1, findings.findings().size());

        String tldrContext = userMessage(aiService.streamedPrompts.get(0));
        assertTrue(tldrContext.contains("Provider-neutral AI"));
        assertTrue(tldrContext.contains("Generate **insights**"));
        assertTrue(tldrContext.contains("Keep the MVP `ticket-only`."));
        assertTrue(tldrContext.contains("id=9001"));
        assertTrue(tldrContext.contains("email=reviewer@example.com"));
        assertFalse(tldrContext.contains("Provider: GITHUB"));
        assertFalse(tldrContext.contains(TICKET_KEY));

        assertEquals(2, aiService.askedPrompts.size());
        String reviewerContext = userMessage(aiService.askedPrompts.get(1));
        assertTrue(reviewerContext.contains("First-pass findings to review"));
        assertTrue(reviewerContext.contains("Candidate: unresolved acceptance behavior"));
    }

    @Test
    void reusesCachedRefinementAndAllowsExplicitRefresh() throws Exception {
        StubAiService aiService = new StubAiService();
        AiCore core = core(Result.ok(githubIssue()), Optional.of(aiService));

        RefinementFindingsResponse first =
                core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY);
        RefinementFindingsResponse cached =
                core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertEquals(first, cached);
        assertEquals(2, aiService.askedPrompts.size());

        core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY, true);

        assertEquals(4, aiService.askedPrompts.size());
    }

    @Test
    void cachesOnlyCompletedTldrOutputAndAllowsExplicitRefresh() throws Exception {
        StubAiService aiService = new StubAiService();
        aiService.streamOutput = "<tldr><p>Cached summary.</p></tldr>";
        AiCore core = core(Result.ok(githubIssue()), Optional.of(aiService));

        core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY).collect().asList().await().indefinitely();
        core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY).collect().asList().await().indefinitely();
        assertEquals(1, aiService.streamedPrompts.size());

        core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY, true)
                .collect().asList().await().indefinitely();
        assertEquals(2, aiService.streamedPrompts.size());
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
                () -> core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY));

        assertEquals(503, exception.getResponse().getStatus());
    }

    @Test
    void groundsEveryOperationWithOnlyTheTicketSelectedSources() throws Exception {
        UUID sourceId = UUID.randomUUID();
        StubAiService aiService = new StubAiService();
        CodeIntelligenceContracts.RetrievalResponse retrieval = new CodeIntelligenceContracts.RetrievalResponse(
                UUID.randomUUID(),
                WORKSPACE_ID,
                List.of(new CodeIntelligenceContracts.SourceProfile(
                        WORKSPACE_ID,
                        sourceId,
                        "abc123",
                        "Web API",
                        "Manage ticket context",
                        List.of("Select repository context"),
                        "Java and Angular",
                        List.of("PostgreSQL"),
                        "Workspace sources",
                        "Bounded contexts")),
                List.of(new CodeIntelligenceContracts.SourceReference(
                        sourceId,
                        "GITHUB",
                        "backlogr-api",
                        "abc123",
                        "src/SourceContext.java",
                        10,
                        18,
                        "class SourceContext {}",
                        0.9)),
                List.of());
        AiCore core = core(
                Result.ok(githubIssue()),
                Optional.of(aiService),
                List.of(sourceId),
                retrieval);

        core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY).collect().asList().await().indefinitely();
        RefinementFindingsResponse findings =
                core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY);

        assertEquals(2, coreGateway(core).requests.size());
        assertEquals(RefinementFindingsResponse.Grounding.TICKET_AND_CODE, findings.grounding());
        List<Prompt> prompts = new ArrayList<>(aiService.streamedPrompts);
        prompts.addAll(aiService.askedPrompts);
        for (Prompt prompt : prompts) {
            String context = userMessage(prompt);
            assertTrue(context.contains("Selected source context"));
            assertTrue(context.contains("Manage ticket context"));
            assertTrue(context.contains("src/SourceContext.java"));
            assertFalse(context.contains("Provider: GITHUB"));
            assertFalse(context.contains(sourceId.toString()));
        }
    }

    @Test
    void fallsBackToTicketOnlyWhenSourceRetrievalFails() throws Exception {
        StubAiService aiService = new StubAiService();
        AiCore core = core(
                Result.ok(githubIssue()),
                Optional.of(aiService),
                List.of(UUID.randomUUID()),
                null);
        core.codeIntelligenceGateway = new CodeIntelligenceGateway() {
            @Override
            public CodeIntelligenceContracts.RetrievalResponse retrieve(
                    CodeIntelligenceContracts.RetrievalRequest request) {
                throw new IllegalStateException("intelligence service unavailable");
            }
        };

        assertEquals(List.of("model-output"),
                core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY)
                        .collect().asList().await().indefinitely());
        assertTrue(userMessage(aiService.streamedPrompts.getFirst()).contains("Provider-neutral AI"));
        assertFalse(userMessage(aiService.streamedPrompts.getFirst()).contains("Selected source context"));
    }

    @Test
    void includesFiveUniqueHighDetailImagesInEveryAnalysisFlow() throws Exception {
        List<TicketMedia> descriptionMedia = List.of(
                media("description-image-1", "https://example.com/step-1.png", "First screen",
                        TicketMediaOrigin.DESCRIPTION, null, "reporter", null),
                media("description-image-2", "https://example.com/step-2.png", "Second screen",
                        TicketMediaOrigin.DESCRIPTION, null, "reporter", null),
                media("description-image-3", "https://example.com/step-3.png", null,
                        TicketMediaOrigin.DESCRIPTION, null, "reporter", null));
        List<TicketMedia> commentMedia = List.of(
                media("comment-9001-image-1", "https://example.com/step-3.png", "Duplicate",
                        TicketMediaOrigin.COMMENT, "9001", "reviewer", "reviewer@example.com"),
                media("comment-9001-image-2", "https://example.com/step-4.png", "Fourth screen",
                        TicketMediaOrigin.COMMENT, "9001", "reviewer", "reviewer@example.com"),
                media("comment-9001-image-3", "https://example.com/step-5.png", "Fifth screen",
                        TicketMediaOrigin.COMMENT, "9001", "reviewer", "reviewer@example.com"),
                media("comment-9001-image-4", "https://example.com/step-6.png", "Excluded screen",
                        TicketMediaOrigin.COMMENT, "9001", "reviewer", "reviewer@example.com"));
        StubAiService aiService = new StubAiService();
        AiCore core = core(Result.ok(githubIssue(descriptionMedia, commentMedia)), Optional.of(aiService));

        core.getTlDr(USER_ID, WORKSPACE_ID, TICKET_KEY).collect().asList().await().indefinitely();
        core.runRefinementAnalysis(USER_ID, WORKSPACE_ID, TICKET_KEY);

        List<Prompt> prompts = List.of(
                aiService.streamedPrompts.get(0),
                aiService.askedPrompts.getFirst(),
                aiService.askedPrompts.get(1));
        for (Prompt prompt : prompts) {
            List<AiContentPart.Image> images = userImages(prompt);
            assertEquals(5, images.size());
            assertEquals("https://example.com/step-1.png", images.getFirst().url());
            assertEquals("https://example.com/step-5.png", images.getLast().url());
            assertTrue(images.stream().allMatch(image -> image.detail() == AiContentPart.ImageDetail.HIGH));
            assertFalse(images.stream().anyMatch(image -> image.url().endsWith("step-6.png")));

            String context = userMessage(prompt);
            assertTrue(context.contains("Image context 1 [origin=ticket description, author=reporter]"));
            assertTrue(context.contains("Alt text: First screen"));
            assertTrue(context.contains(
                    "Image context 4 [origin=comment, commentId=9001, author=reviewer, "
                            + "email=reviewer@example.com]"));
            assertFalse(context.contains("Provider: GITHUB"));
        }
    }

    private AiCore core(Result<TicketWithComments> ticketResult, Optional<AiService> aiService) {
        return core(ticketResult, aiService, List.of(), null);
    }

    private AiCore core(
            Result<TicketWithComments> ticketResult,
            Optional<AiService> aiService,
            List<UUID> selectedSourceIds,
            CodeIntelligenceContracts.RetrievalResponse retrieval) {
        AiCore core = new AiCore();
        core.ticketCore = new StubTicketCore(ticketResult);
        core.ticketContentFormatter = new TicketContentFormatter();
        core.ticketContextCore = new StubTicketContextCore(selectedSourceIds);
        core.codeIntelligenceGateway = new StubCodeIntelligenceGateway(retrieval);
        core.aiServiceFactory = new StubAiServiceFactory(aiService);
        core.aiTelemetry = new AiTelemetry();
        core.refinementFindingsParser = new RefinementFindingsParser(new ObjectMapper());
        core.insightCache = new InMemoryInsightCache();
        core.insightCacheKeyFactory = new InsightCacheKeyFactory();
        core.aiModelProvider = AiModelProvider.GEMINI;
        return core;
    }

    private StubCodeIntelligenceGateway coreGateway(AiCore core) {
        return (StubCodeIntelligenceGateway) core.codeIntelligenceGateway;
    }

    private TicketWithComments githubIssue() throws Exception {
        return githubIssue(List.of(), List.of());
    }

    private TicketWithComments githubIssue(
            List<TicketMedia> descriptionMedia,
            List<TicketMedia> commentMedia) throws Exception {
        TicketAggregateResponse ticket = new TicketAggregateResponse(
                UUID.randomUUID(),
                TICKET_KEY,
                WORKSPACE_ID,
                USER_ID,
                "backlogr/demo",
                "Provider-neutral AI",
                Provider.GITHUB,
                "https://github.com/backlogr/demo/issues/42",
                RichTextContent.markdown("Generate **insights** from the issue and comments."),
                descriptionMedia,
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
                RichTextContent.markdown("Keep the MVP `ticket-only`."),
                commentMedia,
                Instant.parse("2026-07-19T12:10:00Z"),
                Instant.parse("2026-07-19T12:10:00Z"));
        return new TicketWithComments(ticket, List.of(comment));
    }

    private TicketMedia media(
            String id,
            String url,
            String altText,
            TicketMediaOrigin origin,
            String commentId,
            String authorName,
            String authorEmail) {
        return new TicketMedia(
                id,
                TicketMediaType.IMAGE,
                url,
                "image/png",
                altText,
                origin,
                commentId,
                authorName,
                authorEmail);
    }

    private String userMessage(Prompt prompt) {
        return prompt.messages().stream()
                .filter(message -> "user".equals(message.role()))
                .findFirst()
                .orElseThrow()
                .content();
    }

    private List<AiContentPart.Image> userImages(Prompt prompt) {
        return prompt.messages().stream()
                .filter(message -> "user".equals(message.role()))
                .findFirst()
                .orElseThrow()
                .parts().stream()
                .filter(AiContentPart.Image.class::isInstance)
                .map(AiContentPart.Image.class::cast)
                .toList();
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

    private static final class StubTicketContextCore extends TicketContextCore {
        private final List<UUID> sourceIds;

        private StubTicketContextCore(List<UUID> sourceIds) {
            this.sourceIds = sourceIds;
        }

        @Override
        public List<ReadySource> selectedReadySources(UUID workspaceId, String ticketKey) {
            return sourceIds.stream()
                    .map(sourceId -> new ReadySource(sourceId, "test-revision"))
                    .toList();
        }
    }

    private static final class StubCodeIntelligenceGateway extends CodeIntelligenceGateway {
        private final CodeIntelligenceContracts.RetrievalResponse response;
        private final List<CodeIntelligenceContracts.RetrievalRequest> requests = new ArrayList<>();

        private StubCodeIntelligenceGateway(CodeIntelligenceContracts.RetrievalResponse response) {
            this.response = response;
        }

        @Override
        public CodeIntelligenceContracts.RetrievalResponse retrieve(
                CodeIntelligenceContracts.RetrievalRequest request) {
            requests.add(request);
            return response;
        }
    }

    private static final class StubAiService implements AiService {
        private final List<Prompt> askedPrompts = new ArrayList<>();
        private final List<Prompt> streamedPrompts = new ArrayList<>();
        private String streamOutput = "model-output";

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
            String systemMessage = prompt.messages().stream()
                    .filter(message -> "system".equals(message.role()))
                    .findFirst()
                    .orElseThrow()
                    .content();
            if (SystemPromptConstants.REFINEMENT_ANALYSIS.equals(systemMessage)) {
                return Uni.createFrom().item("Candidate: unresolved acceptance behavior");
            }
            return Uni.createFrom().item("""
                    {
                      "summary": "One refinement decision needs attention.",
                      "findings": [{
                        "category": "MISSING_ACCEPTANCE_CRITERION",
                        "title": "Acceptance behavior is unclear",
                        "problem": "The completion behavior is not testable.",
                        "evidence": [{
                          "type": "TICKET_DESCRIPTION",
                          "label": "Ticket description",
                          "excerpt": "Generate insights from the issue and comments."
                        }],
                        "decisionNeeded": "Define the observable completion behavior.",
                        "recommendedChange": {
                          "type": "CLARIFYING_QUESTION",
                          "text": "What observable result confirms completion?"
                        },
                        "verificationRule": "The ticket contains a testable expected result."
                      }]
                    }
                    """);
        }

        @Override
        public Multi<String> stream(Prompt prompt) {
            streamedPrompts.add(prompt);
            return Multi.createFrom().item(streamOutput);
        }
    }

    private static final class InMemoryInsightCache extends InsightCache {
        private final Map<String, Object> values = new HashMap<>();

        @Override
        public <T> Optional<T> get(String operation, String key, Class<T> valueType) {
            return Optional.ofNullable(valueType.cast(values.get(key)));
        }

        @Override
        public <T> void put(String operation, String key, T value, Class<T> valueType) {
            values.put(key, value);
        }
    }
}
