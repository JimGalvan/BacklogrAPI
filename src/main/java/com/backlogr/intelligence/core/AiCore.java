package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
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
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.workspaces.core.BaseCore;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class AiCore extends BaseCore {

    private static final Logger logger = Logger.getLogger(AiCore.class);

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
            String ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.TLDR_MAX_CHUNKS,
                    SourceGroundingConstants.TLDR_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TLDR)
                    .user(ticketContext)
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
            String ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.TEST_CASES_MAX_CHUNKS,
                    SourceGroundingConstants.TEST_CASES_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TEST_CASES)
                    .user(ticketContext)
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
            String ticketContext = formatTicketContext(
                    userId, workspaceId, ticketKey,
                    SourceGroundingConstants.REFINEMENT_MAX_CHUNKS,
                    SourceGroundingConstants.REFINEMENT_MAX_CHARACTERS);
            aiService = getAiService();

            Prompt firstPassPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_ANALYSIS)
                    .user(ticketContext)
                    .build();
            String firstPassFindings = aiService.ask(firstPassPrompt).await().indefinitely();

            Prompt reviewerPrompt = Prompt.builder()
                    .system(SystemPromptConstants.REFINEMENT_REVIEWER)
                    .user("""
                            %s

                            ---

                            First-pass findings to review (plain-text list):
                            %s
                            """.formatted(ticketContext, firstPassFindings))
                    .build();
            return telemetrySpan.observe(aiService, aiService.stream(reviewerPrompt));
        } catch (RuntimeException exception) {
            telemetrySpan.recordFailure(aiService, exception);
            throw exception;
        }
    }

    private String formatTicketContext(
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
        if (sourceIds.isEmpty()) return ticketContext;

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
            return sourceContext.isBlank()
                    ? ticketContext
                    : ticketContext + "\n\nSelected source context:\n" + sourceContext;
        } catch (RuntimeException exception) {
            logger.warnf(
                    "source_context_retrieval_failed workspace_id=%s ticket_key=%s selected_sources=%d failure=%s",
                    workspaceId, ticketKey, sourceIds.size(), exception.getClass().getSimpleName());
            logger.debug("Source context retrieval failure", exception);
            return ticketContext;
        }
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
}
