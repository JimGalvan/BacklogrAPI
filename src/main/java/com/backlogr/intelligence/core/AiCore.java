package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.SystemPromptConstants;
import com.backlogr.intelligence.observability.AiTelemetry;
import com.backlogr.intelligence.observability.AiTelemetry.TelemetrySpan;
import com.backlogr.intelligence.providers.AiService;
import com.backlogr.intelligence.providers.AiServiceFactory;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.core.TicketCore;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.workspaces.core.BaseCore;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.UUID;

@ApplicationScoped
public class AiCore extends BaseCore {

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContentFormatter ticketContentFormatter;

    @Inject
    AiServiceFactory aiServiceFactory;

    @Inject
    AiTelemetry aiTelemetry;

    @ConfigProperty(name = "backlogr.ai.provider", defaultValue = "GEMINI")
    AiModelProvider aiModelProvider;

    public Multi<String> getTlDr(UUID userId, UUID workspaceId, String ticketKey) {
        TelemetrySpan telemetrySpan = aiTelemetry.start("tldr", workspaceId, ticketKey);
        AiService aiService = null;
        try {
            String ticketContext = formatTicketContext(userId, workspaceId, ticketKey);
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
            String ticketContext = formatTicketContext(userId, workspaceId, ticketKey);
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
            String ticketContext = formatTicketContext(userId, workspaceId, ticketKey);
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

    private String formatTicketContext(UUID userId, UUID workspaceId, String ticketKey) {
        TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
        var ticket = ticketWithComments.ticket();
        String description = ticketContentFormatter.extractText(ticket.description());
        String formattedComments = ticketContentFormatter.formatComments(ticketWithComments.comments());
        return """
                Ticket title: %s

                Description:
                %s

                Comments:
                %s
                """.formatted(ticket.title(), description, formattedComments);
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
