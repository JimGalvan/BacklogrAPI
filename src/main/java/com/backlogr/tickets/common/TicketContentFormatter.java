package com.backlogr.tickets.common;

import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.tickets.domain.RichTextContent;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Converts normalized ticket descriptions and comments into prompt-safe plain text. */
@ApplicationScoped
public class TicketContentFormatter {

    public String formatTicket(TicketWithComments ticketWithComments) {
        var ticket = ticketWithComments.ticket();
        return """
                Ticket title: %s

                Description:
                %s

                Priority: %s

                Tags: %s

                Comments:
                %s
                """.formatted(
                ticket.title(),
                extractText(ticket.description()),
                ticket.priority(),
                ticket.tags() == null || ticket.tags().isEmpty()
                        ? "None"
                        : String.join(", ", ticket.tags()),
                formatComments(ticketWithComments.comments()));
    }

    public String formatComments(List<TicketCommentResponse> comments) {
        if (comments == null || comments.isEmpty()) return "No comments.";

        return IntStream.range(0, comments.size())
                .mapToObj(index -> formatComment(index + 1, comments.get(index)))
                .collect(Collectors.joining("\n"));
    }

    private String formatComment(int number, TicketCommentResponse comment) {
        List<String> metadata = new ArrayList<>();
        if (comment.id() != null && !comment.id().isBlank()) {
            metadata.add("id=" + comment.id());
        }

        String author = comment.authorName();
        metadata.add("author=" + (author == null || author.isBlank() ? "Unknown" : author));

        if (comment.authorEmail() != null && !comment.authorEmail().isBlank()) {
            metadata.add("email=" + comment.authorEmail());
        }
        if (comment.createdAt() != null) {
            metadata.add("created=" + comment.createdAt());
        }
        if (comment.updatedAt() != null && !comment.updatedAt().equals(comment.createdAt())) {
            metadata.add("updated=" + comment.updatedAt());
        }

        String body = extractText(comment.body()).strip();
        if (body.isBlank()) body = "(empty comment)";

        return new StringBuilder("Comment ")
                .append(number)
                .append(" [")
                .append(String.join(", ", metadata))
                .append("]: ")
                .append(body)
                .toString();
    }

    /** Returns prompt text from rich content without requiring provider metadata. */
    public String extractText(RichTextContent richText) {
        if (richText == null || richText.content() == null || richText.content().isNull()) return "";
        return switch (richText.format()) {
            case ADF -> extractNodeText(richText.content());
            case MARKDOWN, HTML, PLAIN_TEXT -> richText.content().asText("");
        };
    }

    private String extractNodeText(JsonNode node) {
        if (node == null || node.isNull()) return "";

        String type = node.path("type").asText("");
        if ("text".equals(type)) {
            return node.path("text").asText("");
        }
        if ("hardBreak".equals(type) || "rule".equals(type)) {
            return "\n";
        }

        JsonNode content = node.path("content");
        if (content.isMissingNode() || !content.isArray()) return "";

        StringBuilder builder = new StringBuilder();
        content.forEach(child -> {
            String childText = extractNodeText(child);
            if (!childText.isBlank()) builder.append(childText);
        });

        String result = builder.toString();
        boolean isBlock = switch (type) {
            case "paragraph", "heading", "listItem",
                 "bulletList", "orderedList", "blockquote",
                 "codeBlock", "panel" -> true;
            default -> false;
        };
        return isBlock ? result + "\n" : result;
    }
}
