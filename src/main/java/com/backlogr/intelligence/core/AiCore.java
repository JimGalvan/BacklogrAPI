package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.intelligence.domain.AiContentPart;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.SystemPromptConstants;
import com.backlogr.intelligence.observability.AiTelemetry;
import com.backlogr.intelligence.observability.AiTelemetry.TelemetrySpan;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.AiServiceFactory;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.core.TicketContextCore;
import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketMediaOrigin;
import com.backlogr.tickets.domain.TicketMediaType;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.workspaces.core.BaseCore;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class AiCore extends BaseCore {

    private static final Logger logger = Logger.getLogger(AiCore.class);
    private static final int MAX_IMAGE_CONTEXT = 5;

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContentFormatter ticketContentFormatter;

    @Inject
    TicketContextCore ticketContextCore;

    @Inject
    CodeIntelligenceGateway codeIntelligenceGateway;

    @Inject
    AiServiceFactory aiServiceFactory;

    @Inject
    AiTelemetry aiTelemetry;

    @ConfigProperty(name = "ai.provider", defaultValue = "GEMINI")
    AiModelProvider aiModelProvider;

    public Multi<String> getTlDr(UUID userId, UUID workspaceId, String ticketKey) {
        TelemetrySpan telemetrySpan = aiTelemetry.start("tldr", workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketPromptContext ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.TLDR_MAX_CHUNKS,
                    SourceGroundingConstants.TLDR_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TLDR)
                    .user(ticketContext.parts())
                    .build();
            return telemetrySpan.observe(aiService, aiService.stream(prompt));
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    public Multi<String> generateTestCases(UUID userId, UUID workspaceId, String ticketKey) {
        TelemetrySpan telemetrySpan = aiTelemetry.start("test_cases", workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketPromptContext ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.TEST_CASES_MAX_CHUNKS,
                    SourceGroundingConstants.TEST_CASES_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TEST_CASES)
                    .user(ticketContext.parts())
                    .build();
            return telemetrySpan.observe(aiService, aiService.stream(prompt));
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    public Multi<String> runRefinementAnalysis(UUID userId, UUID workspaceId, String ticketKey) {
        TelemetrySpan telemetrySpan = aiTelemetry.start("refinement", workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketPromptContext ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.REFINEMENT_MAX_CHUNKS,
                    SourceGroundingConstants.REFINEMENT_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt firstPassPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_ANALYSIS)
                    .user(ticketContext.parts())
                    .build();
            String firstPassFindings = aiService.ask(firstPassPrompt).await().indefinitely();

            Prompt reviewerPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_REVIEWER)
                    .user(ticketContext.parts("""
                            %s

                            ---

                            First-pass findings to review (plain-text list):
                            %s
                            """.formatted(ticketContext.text(), firstPassFindings)))
                    .build();
            return telemetrySpan.observe(aiService, aiService.stream(reviewerPrompt));
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    private TicketPromptContext formatTicketContext(
            UUID userId,
            UUID workspaceId,
            String ticketKey,
            int maxChunks,
            int maxCharacters) {
        TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
        var ticket = ticketWithComments.ticket();
        String description = ticketContentFormatter.extractText(ticket.description());
        String formattedComments = ticketContentFormatter.formatComments(ticketWithComments.comments());
        String ticketContext = """
                Ticket title: %s

                Description:
                %s

                Priority: %s

                Tags: %s

                Comments:
                %s
                """.formatted(
                ticket.title(),
                description,
                ticket.priority(),
                ticket.tags() == null || ticket.tags().isEmpty()
                        ? "None"
                        : String.join(", ", ticket.tags()),
                formattedComments);

        List<UUID> sourceIds = ticketContextCore.selectedReadySourceIds(workspaceId, ticketKey);
        List<AiContentPart> mediaParts = formatImageContext(ticketWithComments);
        if (sourceIds.isEmpty()) return new TicketPromptContext(ticketContext, mediaParts);

        try {
            CodeIntelligenceContracts.RetrievalResponse retrieval = codeIntelligenceGateway.retrieve(
                    new CodeIntelligenceContracts.RetrievalRequest(
                            UUID.randomUUID(),
                            workspaceId,
                            sourceIds,
                            ticketContext,
                            maxChunks,
                            maxCharacters));
            String sourceContext = formatSourceContext(retrieval);
            String groundedContext = sourceContext.isBlank()
                    ? ticketContext
                    : ticketContext + "\n\nSelected source context:\n" + sourceContext;
            return new TicketPromptContext(groundedContext, mediaParts);
        } catch (RuntimeException exception) {
            logger.warnf(
                    "source_context_retrieval_failed workspace_id=%s ticket_key=%s selected_sources=%d failure=%s",
                    workspaceId, ticketKey, sourceIds.size(), exception.getClass().getSimpleName());
            logger.debug("Source context retrieval failure", exception);
            return new TicketPromptContext(ticketContext, mediaParts);
        }
    }

    private List<AiContentPart> formatImageContext(TicketWithComments ticketWithComments) {
        Map<String, TicketMedia> uniqueImages = new LinkedHashMap<>();
        addImages(uniqueImages, ticketWithComments.ticket().media());
        for (TicketCommentResponse comment : ticketWithComments.comments()) {
            addImages(uniqueImages, comment.media());
        }

        List<AiContentPart> parts = new ArrayList<>();
        int number = 1;
        for (TicketMedia media : uniqueImages.values()) {
            if (number > MAX_IMAGE_CONTEXT) break;
            parts.add(AiContentPart.text(formatImageLabel(number, media)));
            parts.add(AiContentPart.image(media.url(), AiContentPart.ImageDetail.HIGH));
            number++;
        }
        return List.copyOf(parts);
    }

    private void addImages(Map<String, TicketMedia> images, List<TicketMedia> candidates) {
        if (candidates == null) return;
        candidates.stream()
                .filter(media -> media != null && media.type() == TicketMediaType.IMAGE)
                .forEach(media -> images.putIfAbsent(media.url(), media));
    }

    private String formatImageLabel(int number, TicketMedia media) {
        StringBuilder label = new StringBuilder("\n\nImage context ")
                .append(number)
                .append(" [origin=")
                .append(media.origin() == TicketMediaOrigin.DESCRIPTION ? "ticket description" : "comment");
        if (media.commentId() != null && !media.commentId().isBlank()) {
            label.append(", commentId=").append(media.commentId());
        }
        if (media.authorName() != null && !media.authorName().isBlank()) {
            label.append(", author=").append(media.authorName());
        }
        if (media.authorEmail() != null && !media.authorEmail().isBlank()) {
            label.append(", email=").append(media.authorEmail());
        }
        label.append(']');
        if (media.altText() != null && !media.altText().isBlank()) {
            label.append("\nAlt text: ").append(media.altText());
        }
        return label.toString();
    }

    private String formatSourceContext(CodeIntelligenceContracts.RetrievalResponse retrieval) {
        if (retrieval == null) return "";
        StringBuilder context = new StringBuilder();
        List<CodeIntelligenceContracts.SourceProfile> profiles = retrieval.profiles() == null
                ? List.of()
                : retrieval.profiles();
        for (CodeIntelligenceContracts.SourceProfile profile : profiles) {
            context.append("""
                    Repository profile:
                    Type: %s
                    Purpose: %s
                    Capabilities: %s
                    Stack: %s
                    Integrations: %s
                    Data: %s
                    Architecture: %s

                    """.formatted(
                    profile.type(),
                    profile.purpose(),
                    String.join(", ", profile.capabilities()),
                    profile.stack(),
                    String.join(", ", profile.integrations()),
                    profile.data(),
                    profile.architecture()));
        }
        List<CodeIntelligenceContracts.SourceReference> chunks = retrieval.chunks() == null
                ? List.of()
                : retrieval.chunks();
        for (CodeIntelligenceContracts.SourceReference chunk : chunks) {
            String lines = chunk.startLine() == null
                    ? ""
                    : " (lines %s%s)".formatted(
                            chunk.startLine(),
                            chunk.endLine() == null || chunk.endLine().equals(chunk.startLine())
                                    ? ""
                                    : "-" + chunk.endLine());
            context.append("""
                    Relevant excerpt:
                    Source: %s
                    Path: %s%s
                    Revision: %s
                    %s

                    """.formatted(
                    chunk.sourceName(),
                    chunk.path(),
                    lines,
                    chunk.revision(),
                    chunk.text()));
        }
        return context.toString().strip();
    }

    private TicketWithComments getTicketWithComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<TicketWithComments> result = ticketCore.getTicketWithComments(userId, workspaceId, ticketKey);
        if (!result.isSuccess()) {
            throw new WebApplicationException(result.getMessage(), result.getStatus());
        }
        return result.getValue();
    }

    private AiService getAiService() {
        return aiServiceFactory.resolve(aiModelProvider)
                .orElseThrow(() -> new WebApplicationException("AI service not available.", 503));
    }

    private record TicketPromptContext(String text, List<AiContentPart> mediaParts) {
        private List<AiContentPart> parts() {
            return parts(text);
        }

        private List<AiContentPart> parts(String textContent) {
            List<AiContentPart> parts = new ArrayList<>(mediaParts.size() + 1);
            parts.add(AiContentPart.text(textContent));
            parts.addAll(mediaParts);
            return List.copyOf(parts);
        }
    }
}
