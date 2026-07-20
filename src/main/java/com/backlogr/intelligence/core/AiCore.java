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

    public Multi<String> getTlDr(UUID userId, UUID workspaceId, String ticketKey) {
        logger.infof("Generating TL;DR for ticket %s in workspace %s", ticketKey, workspaceId);

        TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
        var ticket = ticketWithComments.ticket();
        var comments = ticketWithComments.comments();
        String description = ticketContentFormatter.extractText(ticket.description());
        String formattedComments = ticketContentFormatter.formatComments(comments);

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
        return getAiService().stream(prompt);
    }

    public Multi<String> generateTestCases(UUID userId, UUID workspaceId, String ticketKey) {
        logger.infof("Generating test cases for ticket %s in workspace %s", ticketKey, workspaceId);

        TicketWithComments ticketWithComments = getTicketWithComments(userId, workspaceId, ticketKey);
        var ticket = ticketWithComments.ticket();
        var comments = ticketWithComments.comments();
        String description = ticketContentFormatter.extractText(ticket.description());
        String priority = ticket.priority() == null ? "Not set" : ticket.priority().name();
        String tags = ticket.tags() == null || ticket.tags().isEmpty()
                ? "None"
                : String.join(", ", ticket.tags());
        String formattedComments = ticketContentFormatter.formatComments(comments);

        Prompt prompt = Prompt.builder()
                .system(SystemPromptConstants.TEST_CASES)
                .user("""
                        Ticket title: %s

                        Description:
                        %s

                        Priority: %s
                        Tags: %s

                        Comments:
                        %s
                        """.formatted(ticket.title(), description, priority, tags, formattedComments))
                .build();
        return getAiService().stream(prompt);
    }

    public Multi<String> runRefinementAnalysis(UUID userId, UUID workspaceId, String ticketKey) {
        logger.infof("Running refinement analysis for ticket %s in workspace %s", ticketKey, workspaceId);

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
        AiService aiService = getAiService();

        logger.infof("Running first-pass refinement analysis for ticket %s", ticketKey);
        Prompt firstPassPrompt = Prompt.builder()
                .system(SystemPromptConstants.REFINEMENT_ANALYSIS)
                .user(ticketContext)
                .build();
        String firstPassFindings = aiService.ask(firstPassPrompt).await().indefinitely();

        logger.infof("Running reviewer pass for ticket %s", ticketKey);
        Prompt reviewerPrompt = Prompt.builder()
                .system(SystemPromptConstants.REFINEMENT_REVIEWER)
                .user("""
                        %s

                        ---

                        First-pass findings to review (plain-text list):
                        %s
                        """.formatted(ticketContext, firstPassFindings))
                .build();
        return aiService.stream(reviewerPrompt);
    }

    private TicketWithComments getTicketWithComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<TicketWithComments> result = ticketCore.getTicketWithComments(userId, workspaceId, ticketKey);
        if (!result.isSuccess()) {
            throw new WebApplicationException(result.getMessage(), result.getStatus());
        }
        return result.getValue();
    }

    private AiService getAiService() {
        return AiServiceFactory.build(AiModelProvider.GEMINI)
                .orElseThrow(() -> new WebApplicationException("AI service not available.", 503));
    }
}
