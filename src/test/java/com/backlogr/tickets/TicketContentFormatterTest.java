package com.backlogr.tickets;

import com.backlogr.intelligence.domain.SystemPromptConstants;
import com.backlogr.tickets.common.TicketContentFormatter;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.connections.domain.Provider;
import com.backlogr.tickets.domain.TicketPriority;
import com.backlogr.tickets.domain.TicketStatus;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketContentFormatterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TicketContentFormatter formatter = new TicketContentFormatter();

    @Test
    void preservesCommentMetadataRequiredByAiPrompts() throws Exception {
        TicketCommentResponse comment = new TicketCommentResponse(
                "9001",
                "reviewer@example.com",
                "reviewer",
                RichTextContent.adf(document("Keep tickets independent from repositories.")),
                List.of(),
                Instant.parse("2026-07-19T12:10:00Z"),
                Instant.parse("2026-07-19T12:15:00Z"));

        String formatted = formatter.formatComments(List.of(comment));

        assertEquals(
                "Comment 1 [id=9001, author=reviewer, email=reviewer@example.com, "
                        + "created=2026-07-19T12:10:00Z, updated=2026-07-19T12:15:00Z]: "
                        + "Keep tickets independent from repositories.",
                formatted);
    }

    @Test
    void handlesMissingDescriptionAndComments() {
        assertEquals("", formatter.extractText(null));
        assertEquals("No comments.", formatter.formatComments(List.of()));
    }

    @Test
    void formatsTicketContextWithoutProviderOrConnectionDetails() {
        TicketAggregateResponse ticket = new TicketAggregateResponse(
                UUID.randomUUID(),
                "backlogr:demo#42",
                UUID.randomUUID(),
                UUID.randomUUID(),
                "backlogr/demo",
                "Relevant files",
                Provider.GITHUB,
                "https://github.com/backlogr/demo/issues/42",
                RichTextContent.markdown("Find related code."),
                List.of(),
                TicketStatus.TODO,
                TicketPriority.HIGH,
                null,
                null,
                List.of("mvp"),
                Instant.parse("2026-07-20T12:00:00Z"),
                Instant.parse("2026-07-20T12:05:00Z"));

        String formatted = formatter.formatTicket(new TicketWithComments(ticket, List.of()));

        assertTrue(formatted.contains("Ticket title: Relevant files"));
        assertTrue(formatted.contains("Description:\nFind related code."));
        assertTrue(formatted.contains("Priority: HIGH"));
        assertTrue(formatted.contains("Tags: mvp"));
        assertTrue(formatted.contains("Comments:\nNo comments."));
        assertFalse(formatted.contains("GITHUB"));
        assertFalse(formatted.contains("backlogr:demo#42"));
    }

    @Test
    void preservesNativeMarkdownAndCommentMetadataForAiPrompts() {
        String markdown = "### Description\n\nUse `marked` and keep [the link](https://example.com).";
        TicketCommentResponse comment = new TicketCommentResponse(
                "9002",
                "author@example.com",
                "author",
                RichTextContent.markdown(markdown),
                List.of(),
                Instant.parse("2026-07-19T13:00:00Z"),
                Instant.parse("2026-07-19T13:00:00Z"));

        assertEquals(markdown, formatter.extractText(RichTextContent.markdown(markdown)));
        assertTrue(formatter.formatComments(List.of(comment)).contains("id=9002"));
        assertTrue(formatter.formatComments(List.of(comment)).contains("email=author@example.com"));
        assertTrue(formatter.formatComments(List.of(comment)).endsWith(markdown));
    }

    @Test
    void activeSystemPromptsAreProviderAndApplicationNeutral() {
        String prompts = String.join("\n",
                SystemPromptConstants.TLDR,
                SystemPromptConstants.REFINEMENT_ANALYSIS,
                SystemPromptConstants.REFINEMENT_REVIEWER);

        assertFalse(prompts.contains("Jira"));
        assertFalse(prompts.contains("digital menus"));
        assertFalse(prompts.contains("Django"));
        assertFalse(prompts.contains("APPLICATION CONTEXT"));
        assertTrue(SystemPromptConstants.TLDR.contains("data-comment-id"));
        assertTrue(SystemPromptConstants.REFINEMENT_ANALYSIS.contains("SUMMARY:"));
        assertTrue(SystemPromptConstants.REFINEMENT_REVIEWER.contains("refinementAnalysis"));
        assertTrue(SystemPromptConstants.REFINEMENT_REVIEWER.contains("plain-text list"));
        assertFalse(SystemPromptConstants.REFINEMENT_REVIEWER.contains("analysis in JSON format"));
    }

    private JsonNode document(String text) throws Exception {
        return objectMapper.readTree("""
                {
                  "type": "doc",
                  "version": 1,
                  "content": [
                    {"type": "paragraph", "content": [{"type": "text", "text": "%s"}]}
                  ]
                }
                """.formatted(text));
    }
}
