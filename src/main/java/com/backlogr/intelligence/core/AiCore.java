package com.backlogr.intelligence.core;

import com.backlogr.common.Result;
import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import com.backlogr.intelligence.domain.SystemPromptConstants;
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
import org.jboss.logging.Logger;

import java.util.UUID;

@ApplicationScoped
public class AiCore extends BaseCore {

    private static final Logger logger = Logger.getLogger(AiCore.class);

    @Inject
    TicketCore ticketCore;

    @Inject
    TicketContentFormatter ticketContentFormatter;

    @Inject
    AiServiceFactory aiServiceFactory;

    public Multi<String> getTlDr(UUID userId, UUID workspaceId, String ticketKey) {
        String operation = "tldr";
        long startedAt = startOperation(operation, workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
            var ticket = ticketWithComments.ticket();
            var comments = ticketWithComments.comments();
            String description = ticketContentFormatter.extractText(ticket.description());
            String formattedComments = ticketContentFormatter.formatComments(comments);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TLDR)
                    .user("""
                            Ticket title: %s

                            Description:
                            %s

                            Comments:
                            %s
                            """.formatted(ticket.title(), description, formattedComments))
                    .build();
            return observe(operation, workspaceId, ticketKey, aiService, startedAt, aiService.stream(prompt));
        } catch (RuntimeException exception) {
            logFailure(operation, workspaceId, ticketKey, aiService, startedAt, exception);
            throw exception;
        }
    }

    public Multi<String> generateTestCases(UUID userId, UUID workspaceId, String ticketKey) {
        String operation = "test_cases";
        long startedAt = startOperation(operation, workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
            var ticket = ticketWithComments.ticket();
            var comments = ticketWithComments.comments();
            String description = ticketContentFormatter.extractText(ticket.description());
            String priority = ticket.priority() == null ? "Not set" : ticket.priority().name();
            String tags = ticket.tags() == null || ticket.tags().isEmpty()
                    ? "None"
                    : String.join(", ", ticket.tags());
            String formattedComments = ticketContentFormatter.formatComments(comments);
            aiService = getAiService();

            Prompt prompt = Prompt.builder()
                    .system(SystemPromptConstants.TEST_CASES)
                    .user("""
                            Ticket title: %s

                            Description:
                            %s

                            Comments:
                            %s
                            """.formatted(ticket.title(), description, formattedComments))
                    .build();
            return observe(operation, workspaceId, ticketKey, aiService, startedAt, aiService.stream(prompt));
        } catch (RuntimeException exception) {
            logFailure(operation, workspaceId, ticketKey, aiService, startedAt, exception);
            throw exception;
        }
    }

    public Multi<String> runRefinementAnalysis(UUID userId, UUID workspaceId, String ticketKey) {
        String operation = "refinement";
        long startedAt = startOperation(operation, workspaceId, ticketKey);
        AiService aiService = null;
        try {
            TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
            var ticket = ticketWithComments.ticket();
            var comments = ticketWithComments.comments();
            String description = ticketContentFormatter.extractText(ticket.description());
            String formattedComments = ticketContentFormatter.formatComments(comments);
            String ticketContext = """
                    Ticket title: %s

                    Description:
                    %s

                    Comments:
                    %s
                    """.formatted(ticket.title(), description, formattedComments);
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
            return observe(operation, workspaceId, ticketKey, aiService, startedAt, aiService.stream(reviewerPrompt));
        } catch (RuntimeException exception) {
            logFailure(operation, workspaceId, ticketKey, aiService, startedAt, exception);
            throw exception;
        }
    }

    private TicketWithComments getTicketWithComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<TicketWithComments> result = ticketCore.getTicketWithComments(userId, workspaceId, ticketKey);
        if (!result.isSuccess()) {
            throw new WebApplicationException(result.getMessage(), result.getStatus());
        }
        return result.getValue();
    }

    private AiService getAiService() {
        return aiServiceFactory.resolve(AiModelProvider.GEMINI)
                .orElseThrow(() -> new WebApplicationException("AI service not available.", 503));
    }

    private long startOperation(String operation, UUID workspaceId, String ticketKey) {
        logger.infof(
                "ai_operation_started operation=%s workspace_id=%s ticket_key=%s",
                operation, workspaceId, ticketKey);
        return System.nanoTime();
    }

    private Multi<String> observe(
            String operation,
            UUID workspaceId,
            String ticketKey,
            AiService aiService,
            long startedAt,
            Multi<String> stream) {
        return stream
                .onCompletion().invoke(() -> logOutcome(
                        operation, workspaceId, ticketKey, aiService, startedAt, "success", null))
                .onFailure().invoke(exception -> logOutcome(
                        operation, workspaceId, ticketKey, aiService, startedAt,
                        "failure", failureCategory(exception)))
                .onCancellation().invoke(() -> logOutcome(
                        operation, workspaceId, ticketKey, aiService, startedAt, "cancelled", null));
    }

    private void logFailure(
            String operation,
            UUID workspaceId,
            String ticketKey,
            AiService aiService,
            long startedAt,
            RuntimeException exception) {
        logOutcome(operation, workspaceId, ticketKey, aiService, startedAt,
                "failure", failureCategory(exception));
    }

    private void logOutcome(
            String operation,
            UUID workspaceId,
            String ticketKey,
            AiService aiService,
            long startedAt,
            String outcome,
            String failureCategory) {
        String provider = aiService == null ? "unavailable" : aiService.getProvider().name();
        String model = aiService == null ? "unavailable" : aiService.getModelName();
        long durationMillis = Math.max(0, (System.nanoTime() - startedAt) / 1_000_000);
        logger.infof(
                "ai_operation_finished operation=%s workspace_id=%s ticket_key=%s "
                        + "model_provider=%s model_name=%s duration_ms=%d outcome=%s failure_category=%s",
                operation, workspaceId, ticketKey, provider, model,
                durationMillis, outcome, failureCategory == null ? "none" : failureCategory);
    }

    private String failureCategory(Throwable exception) {
        if (exception instanceof WebApplicationException webException) {
            return "http_" + webException.getResponse().getStatus();
        }
        return exception.getClass().getSimpleName();
    }
}
